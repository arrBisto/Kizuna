// ==============================================================================
// KIZUNA v3.2 — net_diagnostics_engine.cpp
// Benign HTTP/2 Endpoint Latency Tester, TLS Chain Verifier & USB-OTG Interface Monitor
// ==============================================================================

#include "net_diagnostics_engine.h"

#include <arpa/inet.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <ifaddrs.h>
#include <netinet/in.h>
#include <sstream>
#include <unistd.h>
#include <unordered_map>

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
#include <curl/curl.h>
#endif

namespace kizuna::netdiag {

namespace {

size_t discard_write_cb(char* /*ptr*/, size_t size, size_t nmemb, void* /*userdata*/) {
    return size * nmemb;
}

std::string read_trimmed(const std::string& path) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    char buf[64]{};
    const ssize_t n = ::read(fd, buf, sizeof(buf) - 1);
    ::close(fd);
    if (n <= 0) return {};
    std::string s(buf, static_cast<size_t>(n));
    while (!s.empty() && (s.back() == '\n' || s.back() == '\r' || s.back() == ' ')) s.pop_back();
    return s;
}

} // namespace

NetDiagnosticsEngine& NetDiagnosticsEngine::instance() noexcept {
    static NetDiagnosticsEngine inst;
    return inst;
}

EndpointProbeResult NetDiagnosticsEngine::probe_https_endpoint(const std::string& url,
                                                               long timeout_ms) const {
    EndpointProbeResult res{};
    if (url.rfind("https://", 0) != 0 && url.rfind("http://", 0) != 0) {
        res.error = "Only http:// and https:// URLs are supported";
        return res;
    }

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
    CURL* curl = curl_easy_init();
    if (!curl) {
        res.error = "curl_easy_init failed";
        return res;
    }

    curl_easy_setopt(curl, CURLOPT_URL, url.c_str());
    curl_easy_setopt(curl, CURLOPT_NOBODY, 1L);
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, &discard_write_cb);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYPEER, 1L);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYHOST, 2L);
    curl_easy_setopt(curl, CURLOPT_CERTINFO, 1L);
    curl_easy_setopt(curl, CURLOPT_HTTP_VERSION, CURL_HTTP_VERSION_2TLS);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT_MS, timeout_ms > 0 ? timeout_ms : 8000L);
    curl_easy_setopt(curl, CURLOPT_USERAGENT, "KIZUNA-NetDiag/3.2");

    const CURLcode rc = curl_easy_perform(curl);
    if (rc != CURLE_OK) {
        res.error = curl_easy_strerror(rc);
    } else {
        curl_easy_getinfo(curl, CURLINFO_RESPONSE_CODE, &res.http_status);
        double dns_s = 0.0, app_s = 0.0, tot_s = 0.0;
        long http_ver = 0;
        curl_easy_getinfo(curl, CURLINFO_NAMELOOKUP_TIME, &dns_s);
        curl_easy_getinfo(curl, CURLINFO_APPCONNECT_TIME, &app_s);
        curl_easy_getinfo(curl, CURLINFO_TOTAL_TIME, &tot_s);
        curl_easy_getinfo(curl, CURLINFO_HTTP_VERSION, &http_ver);

        res.dns_ms = dns_s * 1000.0;
        res.tls_handshake_ms = app_s * 1000.0;
        res.total_ms = tot_s * 1000.0;
        res.http_version = (http_ver == CURL_HTTP_VERSION_2_0) ? "HTTP/2" :
                           (http_ver == CURL_HTTP_VERSION_3)   ? "HTTP/3" : "HTTP/1.1";

        struct curl_certinfo* certinfo = nullptr;
        if (curl_easy_getinfo(curl, CURLINFO_CERTINFO, &certinfo) == CURLE_OK &&
            certinfo && certinfo->num_of_certs > 0) {
            for (struct curl_slist* s = certinfo->certinfo[0]; s; s = s->next) {
                if (s->data && std::strncmp(s->data, "Subject:", 8) == 0) {
                    res.tls_subject = s->data + 8;
                    break;
                }
            }
        }
        res.ok = true;
    }
    curl_easy_cleanup(curl);
#else
    (void)timeout_ms;
    res.error = "libcurl unavailable in this build";
#endif
    return res;
}

std::vector<NetInterfaceTelemetry> NetDiagnosticsEngine::list_interfaces() const {
    std::unordered_map<std::string, NetInterfaceTelemetry> map;

    // Parse /proc/net/dev RX/TX counters
    if (FILE* fp = std::fopen("/proc/net/dev", "r")) {
        char line[512]{};
        int line_no = 0;
        while (std::fgets(line, sizeof(line), fp)) {
            if (++line_no <= 2) continue;
            char ifname[64]{};
            unsigned long long rx_b = 0, tx_b = 0, d = 0;
            if (std::sscanf(line, " %63[^:]: %llu %llu %llu %llu %llu %llu %llu %llu %llu",
                            ifname, &rx_b, &d, &d, &d, &d, &d, &d, &d, &tx_b) >= 10) {
                NetInterfaceTelemetry t{};
                t.name = ifname;
                t.rx_bytes = rx_b;
                t.tx_bytes = tx_b;
                t.oper_state = read_trimmed("/sys/class/net/" + t.name + "/operstate");
                const std::string speed = read_trimmed("/sys/class/net/" + t.name + "/speed");
                if (!speed.empty()) t.link_speed_mbps = static_cast<int>(std::strtol(speed.c_str(), nullptr, 10));
                map[t.name] = std::move(t);
            }
        }
        std::fclose(fp);
    }

    // Attach IPv4 addresses via getifaddrs
    struct ifaddrs* ifaddr = nullptr;
    if (getifaddrs(&ifaddr) == 0) {
        for (auto* ifa = ifaddr; ifa; ifa = ifa->ifa_next) {
            if (!ifa->ifa_name || !ifa->ifa_addr) continue;
            if (ifa->ifa_addr->sa_family == AF_INET) {
                auto* sin = reinterpret_cast<struct sockaddr_in*>(ifa->ifa_addr);
                char ip[INET_ADDRSTRLEN]{};
                if (inet_ntop(AF_INET, &sin->sin_addr, ip, sizeof(ip))) {
                    map[ifa->ifa_name].name = ifa->ifa_name;
                    map[ifa->ifa_name].ipv4 = ip;
                }
            }
        }
        freeifaddrs(ifaddr);
    }

    std::vector<NetInterfaceTelemetry> out;
    out.reserve(map.size());
    for (auto& kv : map) out.push_back(std::move(kv.second));
    return out;
}

std::string NetDiagnosticsEngine::list_interfaces_json() const {
    const auto list = list_interfaces();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        const auto& t = list[i];
        oss << "{\"name\":\"" << t.name
            << "\",\"state\":\"" << (t.oper_state.empty() ? "unknown" : t.oper_state)
            << "\",\"ipv4\":\"" << t.ipv4
            << "\",\"rx_bytes\":" << t.rx_bytes
            << ",\"tx_bytes\":" << t.tx_bytes
            << ",\"speed_mbps\":" << t.link_speed_mbps << "}";
    }
    oss << "]";
    return oss.str();
}

} // namespace kizuna::netdiag
