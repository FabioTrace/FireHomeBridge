# Fire Home Manager

Gerenciador de launchers, botão HOME, diagnóstico e memória para Amazon Fire TV.

**Versão:** 4.0.0  
**Application ID:** `com.fabiotrace.firehomemanager`  
**Branch de validação:** `migration/fire-home-manager-4.0.0`

## Compilação oficial

A compilação ocorre no **GitHub Actions**, em runner Windows. Não é necessário compilar no computador local.

1. Abra **Actions**.
2. Selecione **Fire Home Manager — validação e APK**.
3. Clique em **Run workflow** e escolha `migration/fire-home-manager-4.0.0`.
4. Baixe o artefato `FireHomeManager-4.0.0-Install` após sucesso.

O artefato inclui APK, SHA-256, instalador, reversão e instruções. O workflow remonta o pacote-fonte versionado em blocos, verifica o SHA-256 integral, executa testes, valida a fonte, compila e assina com a keystore original.

## Migração

A versão 4.0.0 adota identidade Android própria. O aplicativo anterior não deve ser removido antes dos testes no Fire TV. O instalador pausa o mecanismo anterior, preserva configurações globais importantes, ativa o novo serviço e cria backup para reversão.

O repositório continua chamado `ProjectivyBridge` por continuidade do endereço Git. A marca do aplicativo é **Fire Home Manager**.
