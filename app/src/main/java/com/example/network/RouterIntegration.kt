package com.example.network

import com.example.data.model.DhcpClientEntry
import com.example.data.model.DhcpImportResult

data class RouterIntegrationCapability(
    val routerModel: String,
    val automaticApiSupported: Boolean,
    val supportedProtocolsSummary: String,
    val userNotice: String,
    val manualExportSteps: List<String>
)

/**
 * Modular interface allowing future verified router API integrations without scraping web UIs
 * or storing administrator passwords in plain text.
 */
interface RouterIntegration {
    val capability: RouterIntegrationCapability
    suspend fun fetchLiveDhcpClients(): Result<List<DhcpClientEntry>>
    fun parseJsonImport(rawJson: String): DhcpImportResult
    fun parseCsvImport(rawCsv: String): DhcpImportResult
}

/**
 * TP-Link TL-WR840N V5 integration.
 * Verified fact: stock firmware does NOT expose a documented local REST API, SNMP, SSH, Telnet,
 * or plain-text DHCP export endpoint. Never scrapes login pages or saves admin passwords.
 */
class TpLinkWr840nV5Integration : RouterIntegration {

    override val capability = RouterIntegrationCapability(
        routerModel = "TP-Link TL-WR840N V5 (2.4 GHz)",
        automaticApiSupported = false,
        supportedProtocolsSummary = "Local API: Not exposed · SNMP: Not supported · SSH/Telnet: Not supported · Plain-text DHCP Export: Unavailable",
        userNotice = "Automatic router integration is not supported or has not been verified. Please import the DHCP client list.",
        manualExportSteps = listOf(
            "Open a browser on your phone connected to your Wi-Fi and visit http://192.168.0.1 (or http://tplinkwifi.net).",
            "Sign in directly inside your browser. Shield Radar never asks for or stores router passwords.",
            "Navigate to DHCP → DHCP Clients List in the TP-Link web interface.",
            "Note each Client Name, MAC Address, Assigned IP, and Lease Time.",
            "Enter clients manually below, or import a JSON/CSV file you created from the list."
        )
    )

    override suspend fun fetchLiveDhcpClients(): Result<List<DhcpClientEntry>> {
        return Result.failure(UnsupportedOperationException(capability.userNotice))
    }

    override fun parseJsonImport(rawJson: String): DhcpImportResult = DhcpImportParser.parseJson(rawJson)

    override fun parseCsvImport(rawCsv: String): DhcpImportResult = DhcpImportParser.parseCsv(rawCsv)
}
