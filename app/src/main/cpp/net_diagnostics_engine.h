#pragma once

// ==============================================================================
// KIZUNA v3.2 — net_diagnostics_engine.h
// Benign HTTP/2 Endpoint Latency Tester, TLS Chain Verifier & USB-OTG Interface Monitor
// Engineered strictly for local device-to-PC development diagnostics.
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::netdiag {

struct EndpointProbeResult {
    bool        ok = false;
    long        http_status = 0;
    double      dns_ms = 0.0;
    double      tls_handshake_ms = 0.0;
    double      total_ms = 0.0;
    std::string http_version;
    std::string tls_subject;
    std::string error;
};

struct NetInterfaceTelemetry {
    std::string name;        // e.g. wlan0, eth0, usb0
    std::string oper_state;  // up / down / unknown
    std::string ipv4;
    uint64_t    rx_bytes = 0;
    uint64_t    tx_bytes = 0;
    int         link_speed_mbps = -1;
};

class NetDiagnosticsEngine {
public:
    static NetDiagnosticsEngine& instance() noexcept;

    // Measures DNS, TLS handshake, HTTP/2 negotiation, and total round-trip latency
    EndpointProbeResult probe_https_endpoint(const std::string& url, long timeout_ms = 8000) const;

    // Reads active Android network & USB-C OTG Ethernet interfaces (read-only telemetry)
    std::vector<NetInterfaceTelemetry> list_interfaces() const;
    std::string list_interfaces_json() const;

private:
    NetDiagnosticsEngine() = default;
};

} // namespace kizuna::netdiag
