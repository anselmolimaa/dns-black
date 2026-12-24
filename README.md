# DNS Black (Android)

Aplicativo Android nativo (Kotlin + Jetpack Compose + Material 3) minimalista em preto OLED para escolher e aplicar servidores DNS de forma **independente para Wi-Fi e Rede Móvel**, com um **Agente inteligente** interno para descobrir, testar e aplicar os melhores DNS em tempo real.

## Download do APK

Baixe a versão mais recente (`v1.1.0`, ~1,5 MB) na página de Releases:
- **Página da Release**: https://github.com/anselmolimaa/dns-black/releases/tag/v1.1.0
- **Download direto do APK**: https://github.com/anselmolimaa/dns-black/releases/download/v1.1.0/DNS-Black.apk

## Recursos principais

- **Perfis separados para Wi-Fi e Rede Móvel (4G/5G)**: o serviço `DnsVpnService` monitora a rede física via `ConnectivityManager` e alterna automaticamente o DNS ativo ao trocar entre Wi-Fi e dados móveis.
- **VPN local leve (sem root)**: intercepta **apenas** o IP DNS virtual `10.254.254.254/32` (rota `/32`). Todo o restante do tráfego passa direto pela conexão física.
- **Visual DNS Black & transições minimalistas (Material 3 Motion)**: tema preto OLED (`#050507`) com transições **Fade Through + micro-deslocamento direcional** entre abas.
- **Agente autônomo de otimização (`DnsAgentEngine`)**:
  - Diagnóstico automático da rede e leitura do DNS da operadora/roteador para baseline.
  - Triagem rápida paralela no catálogo (Cloudflare, Google, Quad9, AdGuard, Control D, NextDNS, OpenDNS, Mullvad, CleanBrowsing, DNS.SB, Gcore) + DNS personalizados.
  - Bateria aprofundada nos finalistas com 5 domínios reais (`google.com`, `cloudflare.com`, `uol.com.br`, `youtube.com`, `github.com`), medindo mediana, jitter, perda e detecção básica de *DNS hijack* (`NXDOMAIN`).
  - Pontuação 0–100 ponderada pelo objetivo: **Equilibrado**, **Velocidade / Jogos**, **Privacidade**, **Bloqueio de Anúncios** ou **Proteção Familiar**.
  - Chat interativo com ações rápidas.
- **UDP/53 e DoH (DNS-over-HTTPS)**, failover automático e varredura periódica via `WorkManager`.
- **Modo opcional DNS Privado (DoT)** via `WRITE_SECURE_SETTINGS` (ADB).

## Como compilar

```bash
gradle testDebugUnitTest assembleRelease
```

O APK otimizado (R8 + `shrinkResources`) é gerado em `app/build/outputs/apk/release/DNS-Black-release.apk`.
