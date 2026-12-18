# ⚡ KIX Pocket POS

[English](README.md)

Terminal de ponto de venda Android nativo para receber pagamentos
**Bitcoin Lightning** — o irmão de bolso do
[KIX-WEB-POS](https://github.com/Hexarcs/KIX-WEB-POS) e do POS ESP32
baremetal. Propósito único: sem loja, sem carrinho, sem moeda fiduciária.

## Instalar via F-Droid (repositório Hexarcs)

1. No app F-Droid, abra **Configurações → Repositórios → +**.
2. Cole a URL do repositório abaixo — ou escaneie o QR code.
3. Busque por **KIX Pocket POS** e instale. As atualizações chegam
   pelo F-Droid como qualquer outro app.

```
https://hexarcs.com.br/static/fdroid/repo?fingerprint=C59E6743600F147C3F9816CEBAA807BD883FB32B0A9E31FED82B22C90B991D6E
```

![QR code do repositório F-Droid da Hexarcs](docs/qr-repositorio-fdroid.png)

## Como funciona

1. O operador digita o valor em satoshis no teclado grande.
2. O app pede uma invoice Lightning à sua instância **LNbits**.
3. QR code + BOLT11 copiável aparecem com contagem de expiração.
4. O app consulta o LNbits a cada 3 segundos até confirmar o
   pagamento e mostra a tela **PAGO**.

A consulta tolera quedas de conexão ("sem conexão, tentando de
novo…"), o que importa em redes instáveis.

## Configuração

Toque na engrenagem e informe:

- **URL da API do LNbits** — URL base ou o endpoint completo
  `/api/v1/payments` (o app normaliza).
- **API key** — use uma chave **Invoice/read**, nunca a Admin.
  A chave é digitada no aparelho e fica só nele; nenhuma chave
  vai dentro do APK.

Use **Testar conexão** para validar sem criar invoice. Sem
configuração, a tela principal avisa e a geração fica desabilitada.

## Compilar

Java puro, zero dependências de terceiros (o codificador QR está
em `QrEncoder.java`). Abra no Android Studio ou compile com Gradle:

```bash
./gradlew assembleDebug
```

## Segurança / limitações

- A API key fica em `SharedPreferences` comum — mais um motivo
  para usar só chave Invoice/read.
- HTTP sem criptografia é permitido para LNbits local; prefira
  HTTPS ou VPN (ex.: Tailscale) em produção.
- Valores só em satoshis inteiros, sem conversão fiduciária.
- Sem login de operador: quem estiver com o celular desbloqueado
  pode criar invoices (mas não gastar fundos com chave Invoice/read).

## Licença

MIT — veja [LICENSE](LICENSE). Hexarcs Global KIX — infraestrutura empresarial open-source.
