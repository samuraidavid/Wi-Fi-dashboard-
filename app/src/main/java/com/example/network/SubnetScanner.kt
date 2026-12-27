package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DiscoveredHost
import com.example.data.model.DiscoveryMethod
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ScanProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Polite, bounded local-subnet scanner.
 * - Uses limited ICMP reachability checks, gentle TCP connect probes on a tiny standard set of
 *   local service ports, and brief mDNS/DNS-SD discovery via Android NsdManager.
 * - Never performs aggressive port scanning, brute force, or password guessing.
 * - Never invents MAC addresses or hostnames.
 */
class SubnetScanner(private val context: Context) {

    companion object {
        // Minimal non-aggressive discovery ports commonly open on home routers/phones/LAN services
        private val PROBE_PORTS = listOf(80, 443, 53, 8080, 62078)
        private const val ICMP_TIMEOUT_MS = 280
        private const val TCP_TIMEOUT_MS = 180
        private const val MAX_CONCURRENCY = 16
        private const val MDNS_WINDOW_MS = 3200L
        private const val MAX_LOG_LINES = 80
        private val MDNS_TYPES = listOf("_http._tcp.", "_ipp._tcp.", "_airplay._tcp.", "_googlecast._tcp.")
    }

    suspend fun scanSubnet(
        snapshot: NetworkSnapshot,
        onProgress: (ScanProgress) -> Unit
    ): Result<List<DiscoveredHost>> = withContext(Dispatchers.IO) {
        val localIp = snapshot.localIpv4
            ?: return@withContext Result.failure(IllegalStateException("Local IPv4 address unavailable."))
        val prefix = snapshot.prefixLength ?: 24
        val targets = SubnetCalculator.generateTargetHosts(localIp, prefix, snapshot.gatewayIp)

        if (targets.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No scannable subnet hosts derived from $localIp/$prefix."))
        }

        val discovered = ConcurrentHashMap<String, DiscoveredHost>()
        val mdnsNames = ConcurrentHashMap<String, String>()
        val scannedCount = AtomicInteger(0)
        val confirmedCount = AtomicInteger(0)
        val uncertainCount = AtomicInteger(0)
        val mdnsCount = AtomicInteger(0)
        val logMutex = Mutex()
        val liveLog = ArrayDeque<String>()

        suspend fun appendLog(line: String, currentIp: String? = null) {
            val snapshotLog = logMutex.withLock {
                liveLog.addFirst(line)
                while (liveLog.size > MAX_LOG_LINES) liveLog.removeLast()
                liveLog.toList()
            }
            onProgress(
                ScanProgress(
                    isRunning = true,
                    scannedHosts = scannedCount.get(),
                    totalHosts = targets.size,
                    currentTargetIp = currentIp,
                    confirmedFound = confirmedCount.get(),
                    uncertainFound = uncertainCount.get(),
                    mdnsFound = mdnsCount.get(),
                    liveLog = snapshotLog,
                    statusMessage = "Probing ${snapshot.subnetCidr ?: localIp} (${scannedCount.get()}/${targets.size})"
                )
            )
        }

        appendLog("Started authorized scan on ${snapshot.subnetCidr ?: "$localIp/$prefix"} (${targets.size} targets)")

        val semaphore = Semaphore(MAX_CONCURRENCY)

        try {
            coroutineScope {
                // Launch brief mDNS discovery in parallel
                val mdnsJob = async {
                    runMdnsDiscovery(mdnsNames) { ip, serviceName ->
                        mdnsCount.incrementAndGet()
                        val existing = discovered[ip]
                        if (existing == null) {
                            discovered[ip] = DiscoveredHost(
                                ipAddress = ip,
                                hostName = serviceName,
                                method = DiscoveryMethod.MDNS,
                                confidenceLevel = ConfidenceLevel.CONFIRMED,
                                detail = "mDNS announce: $serviceName"
                            )
                            confirmedCount.incrementAndGet()
                        } else {
                            discovered[ip] = existing.copy(
                                hostName = existing.hostName ?: serviceName,
                                confidenceLevel = ConfidenceLevel.CONFIRMED
                            )
                        }
                    }
                }

                // Bounded host probes
                targets.map { targetIp ->
                    async {
                        semaphore.withPermit {
                            val result = probeHost(targetIp, snapshot.gatewayIp, mdnsNames[targetIp])
                            val done = scannedCount.incrementAndGet()
                            if (result != null) {
                                discovered.merge(targetIp, result) { old, new ->
                                    mergeHosts(old, new)
                                }
                                if (result.confidenceLevel == ConfidenceLevel.CONFIRMED) {
                                    confirmedCount.incrementAndGet()
                                } else {
                                    uncertainCount.incrementAndGet()
                                }
                                appendLog(
                                    "FOUND $targetIp [${result.method.label} · ${result.confidenceLevel.label}]${result.latencyMs?.let { " ${it}ms" } ?: ""}",
                                    targetIp
                                )
                            } else if (done % 12 == 0 || done == targets.size) {
                                appendLog("Checked $done/${targets.size} hosts...", targetIp)
                            }
                        }
                    }
                }.awaitAll()

                mdnsJob.await()
            }

            appendLog("Scan complete: ${discovered.size} host(s) responded.")
            Result.success(discovered.values.sortedBy {
                runCatching { SubnetCalculator.ipv4ToInt(it.ipAddress) }.getOrDefault(0)
            })
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    private fun probeHost(
        ip: String,
        gatewayIp: String?,
        knownMdnsName: String?
    ): DiscoveredHost? {
        var icmpHit = false
        var latencyMs: Long? = null
        val start = System.currentTimeMillis()
        try {
            val inet = InetAddress.getByName(ip)
            icmpHit = inet.isReachable(ICMP_TIMEOUT_MS)
            if (icmpHit) {
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            }
        } catch (_: Exception) {
            // Host unreachable or socket permission denied
        }

        val openPorts = mutableListOf<Int>()
        // If ICMP didn't reply (or gateway), perform gentle TCP connect checks
        if (!icmpHit || ip == gatewayIp) {
            for (port in PROBE_PORTS) {
                if (isTcpPortOpen(ip, port, TCP_TIMEOUT_MS)) {
                    openPorts.add(port)
                    if (latencyMs == null) {
                        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    }
                    // One open local port is enough to confirm reachability without port scanning
                    if (!icmpHit && openPorts.size >= 1) break
                }
            }
        }

        val hasMdns = !knownMdnsName.isNullOrBlank()
        if (!icmpHit && openPorts.isEmpty() && !hasMdns) {
            return null
        }

        val method = when {
            icmpHit && openPorts.isNotEmpty() -> DiscoveryMethod.ICMP_AND_TCP
            icmpHit -> DiscoveryMethod.ICMP
            openPorts.isNotEmpty() -> DiscoveryMethod.TCP_PROBE
            else -> DiscoveryMethod.MDNS
        }

        val confidence = when {
            icmpHit || openPorts.isNotEmpty() || hasMdns -> ConfidenceLevel.CONFIRMED
            else -> ConfidenceLevel.LIKELY
        }

        val hostLabel = knownMdnsName ?: if (ip == gatewayIp) "Default Gateway / Router" else null

        return DiscoveredHost(
            ipAddress = ip,
            hostName = hostLabel,
            macAddress = null, // Never fabricated — Android restricts ARP access
            method = method,
            confidenceLevel = confidence,
            latencyMs = latencyMs,
            openProbePorts = openPorts,
            detail = if (ip == gatewayIp) "Gateway router" else ""
        )
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun mergeHosts(old: DiscoveredHost, new: DiscoveredHost): DiscoveredHost {
        val mergedConfidence = if (
            old.confidenceLevel == ConfidenceLevel.CONFIRMED ||
            new.confidenceLevel == ConfidenceLevel.CONFIRMED
        ) ConfidenceLevel.CONFIRMED else new.confidenceLevel
        val mergedMethod = when {
            old.method == DiscoveryMethod.ICMP && new.method == DiscoveryMethod.TCP_PROBE -> DiscoveryMethod.ICMP_AND_TCP
            old.method == DiscoveryMethod.TCP_PROBE && new.method == DiscoveryMethod.ICMP -> DiscoveryMethod.ICMP_AND_TCP
            else -> new.method
        }
        return old.copy(
            hostName = old.hostName ?: new.hostName,
            method = mergedMethod,
            confidenceLevel = mergedConfidence,
            latencyMs = old.latencyMs ?: new.latencyMs,
            openProbePorts = (old.openProbePorts + new.openProbePorts).distinct()
        )
    }

    private suspend fun runMdnsDiscovery(
        mdnsNames: ConcurrentHashMap<String, String>,
        onDiscovered: (ip: String, name: String) -> Unit
    ) {
        val nsdManager = runCatching {
            context.getSystemService(NsdManager::class.java)
        }.getOrNull() ?: return

        val wifiManager = runCatching {
            context.applicationContext.getSystemService(WifiManager::class.java)
        }.getOrNull()

        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("ShieldRadarMdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        try {
            MDNS_TYPES.forEach { serviceType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(service: NsdServiceInfo) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val ip = SubnetCalculator.formatInetAddressIpv4(serviceInfo.host)
                                    val name = serviceInfo.serviceName?.takeIf { it.isNotBlank() }
                                    if (ip != null && name != null) {
                                        mdnsNames.putIfAbsent(ip, name)
                                        onDiscovered(ip, name)
                                    }
                                }
                            })
                        }
                    }
                    override fun onServiceLost(service: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                val started = runCatching {
                    nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    true
                }.getOrDefault(false)
                if (started) listeners.add(listener)
            }
            delay(MDNS_WINDOW_MS)
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            listeners.forEach { l -> runCatching { nsdManager.stopServiceDiscovery(l) } }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }
}
