# Fire Home Bridge

Aplicativo auxiliar independente para Amazon Fire TV: catálogo e configuração de launchers, tratamento do botão HOME, diagnóstico e manutenção seletiva de memória.

**Versão:** 4.0.0  
**Nome exibido:** Fire Home Bridge  
**Application ID:** `com.firehome.manager`  
**Compatibilidade declarada:** Android API 25 ou superior

## Gerar e baixar o APK

**Toda a compilação acontece no GitHub Actions.** Não é necessário instalar Java, Android SDK, baixar dependências ou compilar no PC.

1. Abra a aba **Actions** deste repositório.
2. Selecione **Fire Home Bridge — build e APK** na branch `migration/fire-home-manager-4.0.0`.
3. Abra a execução mais recente e aguarde os trabalhos terminarem com sucesso.
4. Em **Artifacts**, baixe `FireHomeBridge-4.0.0-Install`. O pacote contém o APK pronto, SHA-256, instalador e instruções.

O workflow recompõe a fonte, confere seu SHA-256, executa os sete testes Java, prepara a keystore original apenas no runner, compila, assina e verifica o APK. A chave privada não é incluída no repositório nem no artefato. O segredo da keystore e a senha permanecem nas configurações de Secrets do GitHub.

## Identidade e migração

A versão 4.0.0 usa uma identidade Android própria: `com.firehome.manager`. É instalada como um aplicativo novo; não substitui `tv.dumbtv.home`. As permissões ADB e o serviço de Acessibilidade precisam ser configurados novamente. Não remova o aplicativo antigo antes de validar a nova versão no Fire TV.

O repositório mantém o nome ProjectivyBridge para preservar o endereço Git. A marca do aplicativo é Fire Home Bridge.

## Limites conhecidos

A compilação e os testes automatizados não comprovam o comportamento do botão HOME no hardware. O Fire OS pode mostrar a interface Amazon antes do redirecionamento; não há garantia de ausência absoluta de quadros Amazon em todos os firmwares. Latência, inicialização, permissões e comportamento físico precisam ser verificados no aparelho, idealmente com captura HDMI.

## Assinatura

O APK deve ser assinado com a keystore original, alias `projectivybridge`, cuja impressão digital de referência está em `CERTIFICADO-REFERENCIA-SHA256.txt`. Se a chave original não estiver configurada nos Secrets do GitHub, o workflow interrompe a execução sem gerar um APK com uma assinatura substituta.
