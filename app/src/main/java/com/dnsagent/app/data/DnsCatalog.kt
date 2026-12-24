package com.dnsagent.app.data

/**
 * Curated list of reliable public DNS resolvers with strong global & Brazil PoP presence.
 */
object DnsCatalog {

    val builtInServers: List<DnsServer> = listOf(
        DnsServer(
            id = "cloudflare",
            name = "Cloudflare",
            primaryIp = "1.1.1.1",
            secondaryIp = "1.0.0.1",
            dotHostname = "1dot1dot1dot1.cloudflare-dns.com",
            dohUrl = "https://cloudflare-dns.com/dns-query",
            category = DnsCategory.GENERAL,
            provider = "Cloudflare",
            description = "Excelente presença no Brasil (Anycast), focado em baixa latência e privacidade.",
            supportsDnssec = true,
            noLogs = true
        ),
        DnsServer(
            id = "cloudflare_malware",
            name = "Cloudflare Segurança",
            primaryIp = "1.1.1.2",
            secondaryIp = "1.0.0.2",
            dotHostname = "security.cloudflare-dns.com",
            dohUrl = "https://security.cloudflare-dns.com/dns-query",
            category = DnsCategory.SECURITY,
            provider = "Cloudflare",
            description = "Mesma velocidade da Cloudflare com bloqueio automático de malware e phishing.",
            supportsDnssec = true,
            noLogs = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "cloudflare_family",
            name = "Cloudflare Família",
            primaryIp = "1.1.1.3",
            secondaryIp = "1.0.0.3",
            dotHostname = "family.cloudflare-dns.com",
            dohUrl = "https://family.cloudflare-dns.com/dns-query",
            category = DnsCategory.FAMILY,
            provider = "Cloudflare",
            description = "Bloqueia malware e conteúdo adulto mantendo alta velocidade.",
            supportsDnssec = true,
            noLogs = true,
            blocksMalware = true,
            blocksAdult = true
        ),
        DnsServer(
            id = "google",
            name = "Google Public DNS",
            primaryIp = "8.8.8.8",
            secondaryIp = "8.8.4.4",
            dotHostname = "dns.google",
            dohUrl = "https://dns.google/dns-query",
            category = DnsCategory.GENERAL,
            provider = "Google",
            description = "Altíssima disponibilidade e ótima rota em provedores brasileiros.",
            supportsDnssec = true,
            noLogs = false
        ),
        DnsServer(
            id = "quad9",
            name = "Quad9 Seguro",
            primaryIp = "9.9.9.9",
            secondaryIp = "149.112.112.112",
            dotHostname = "dns.quad9.net",
            dohUrl = "https://dns.quad9.net/dns-query",
            category = DnsCategory.SECURITY,
            provider = "Quad9 (Suíça)",
            description = "Sem fins lucrativos, focado em privacidade e bloqueio de domínios maliciosos.",
            supportsDnssec = true,
            noLogs = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "quad9_unsecured",
            name = "Quad9 Sem Filtro",
            primaryIp = "9.9.9.10",
            secondaryIp = "149.112.112.10",
            dotHostname = "dns10.quad9.net",
            dohUrl = "https://dns10.quad9.net/dns-query",
            category = DnsCategory.PRIVACY,
            provider = "Quad9 (Suíça)",
            description = "Resolução pura sem bloqueio nem DNSSEC, mantendo política estrita de privacidade.",
            supportsDnssec = false,
            noLogs = true
        ),
        DnsServer(
            id = "adguard",
            name = "AdGuard DNS",
            primaryIp = "94.140.14.14",
            secondaryIp = "94.140.15.15",
            dotHostname = "dns.adguard-dns.com",
            dohUrl = "https://dns.adguard-dns.com/dns-query",
            category = DnsCategory.ADBLOCK,
            provider = "AdGuard",
            description = "Bloqueia anúncios, rastreadores e sites maliciosos em apps e navegadores.",
            supportsDnssec = true,
            noLogs = true,
            blocksAds = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "adguard_family",
            name = "AdGuard Família",
            primaryIp = "94.140.14.15",
            secondaryIp = "94.140.15.16",
            dotHostname = "family.adguard-dns.com",
            dohUrl = "https://family.adguard-dns.com/dns-query",
            category = DnsCategory.FAMILY,
            provider = "AdGuard",
            description = "Bloqueia anúncios, trackers, malware e conteúdo impróprio.",
            supportsDnssec = true,
            noLogs = true,
            blocksAds = true,
            blocksMalware = true,
            blocksAdult = true
        ),
        DnsServer(
            id = "opendns",
            name = "OpenDNS Home",
            primaryIp = "208.67.222.222",
            secondaryIp = "208.67.220.220",
            dotHostname = "dns.opendns.com",
            dohUrl = "https://doh.opendns.com/dns-query",
            category = DnsCategory.SECURITY,
            provider = "Cisco",
            description = "Servidor veterano e muito estável com proteção contra phishing.",
            supportsDnssec = true,
            noLogs = false,
            blocksMalware = true
        ),
        DnsServer(
            id = "opendns_family",
            name = "OpenDNS FamilyShield",
            primaryIp = "208.67.222.123",
            secondaryIp = "208.67.220.123",
            dotHostname = "familyshield.opendns.com",
            dohUrl = "https://doh.familyshield.opendns.com/dns-query",
            category = DnsCategory.FAMILY,
            provider = "Cisco",
            description = "Filtro parental automático pré-configurado pela Cisco.",
            supportsDnssec = true,
            noLogs = false,
            blocksMalware = true,
            blocksAdult = true
        ),
        DnsServer(
            id = "controld_ads",
            name = "Control D (Ads)",
            primaryIp = "76.76.2.2",
            secondaryIp = "76.76.10.2",
            dotHostname = "p2.freedns.controld.com",
            dohUrl = "https://freedns.controld.com/p2",
            category = DnsCategory.ADBLOCK,
            provider = "Control D",
            description = "Bloqueia anúncios, rastreadores e malware com excelente rede Anycast.",
            supportsDnssec = true,
            noLogs = true,
            blocksAds = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "controld_unfiltered",
            name = "Control D Rápido",
            primaryIp = "76.76.2.0",
            secondaryIp = "76.76.10.0",
            dotHostname = "p0.freedns.controld.com",
            dohUrl = "https://freedns.controld.com/p0",
            category = DnsCategory.PRIVACY,
            provider = "Control D",
            description = "DNS Anycast rápido e sem logs, sem filtragem de conteúdo.",
            supportsDnssec = true,
            noLogs = true
        ),
        DnsServer(
            id = "nextdns",
            name = "NextDNS Público",
            primaryIp = "45.90.28.0",
            secondaryIp = "45.90.30.0",
            dotHostname = "dns.nextdns.io",
            dohUrl = "https://dns.nextdns.io",
            category = DnsCategory.PRIVACY,
            provider = "NextDNS",
            description = "Rede moderna com servidores em São Paulo e suporte completo a DoH/DoT.",
            supportsDnssec = true,
            noLogs = true
        ),
        DnsServer(
            id = "mullvad_adblock",
            name = "Mullvad AdBlock",
            primaryIp = "194.242.2.3",
            secondaryIp = "194.242.2.4",
            dotHostname = "adblock.dns.mullvad.net",
            dohUrl = "https://adblock.dns.mullvad.net/dns-query",
            category = DnsCategory.ADBLOCK,
            provider = "Mullvad (Suécia)",
            description = "Alta privacidade com bloqueio de anúncios e trackers, sem registro de logs.",
            supportsDnssec = true,
            noLogs = true,
            blocksAds = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "cleanbrowsing_security",
            name = "CleanBrowsing Segurança",
            primaryIp = "185.228.168.9",
            secondaryIp = "185.228.169.9",
            dotHostname = "security-filter-dns.cleanbrowsing.org",
            dohUrl = "https://doh.cleanbrowsing.org/doh/security-filter/",
            category = DnsCategory.SECURITY,
            provider = "CleanBrowsing",
            description = "Focado em bloquear phishing, spyware e domínios recém-comprometidos.",
            supportsDnssec = true,
            noLogs = true,
            blocksMalware = true
        ),
        DnsServer(
            id = "dnssb",
            name = "DNS.SB",
            primaryIp = "185.222.222.222",
            secondaryIp = "45.11.45.11",
            dotHostname = "dot.sb",
            dohUrl = "https://doh.dns.sb/dns-query",
            category = DnsCategory.PRIVACY,
            provider = "DNS.SB",
            description = "Servidor europeu independente, sem censura e sem registros de acesso.",
            supportsDnssec = true,
            noLogs = true
        ),
        DnsServer(
            id = "gcore",
            name = "Gcore DNS",
            primaryIp = "95.85.95.85",
            secondaryIp = "2.56.220.2",
            dotHostname = null,
            dohUrl = null,
            category = DnsCategory.GENERAL,
            provider = "Gcore",
            description = "Boa alternativa global com presença na América Latina e baixa latência.",
            supportsDnssec = true,
            noLogs = true
        )
    )

    fun allServers(customServers: List<DnsServer>): List<DnsServer> =
        builtInServers + customServers

    fun findById(id: String, customServers: List<DnsServer>): DnsServer? =
        allServers(customServers).firstOrNull { it.id == id } ?: builtInServers.firstOrNull()

    fun isValidIpv4(ip: String): Boolean {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            if (part.isEmpty() || part.length > 3) return false
            val num = part.toIntOrNull() ?: return false
            num in 0..255 && part == num.toString()
        }
    }
}
