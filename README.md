# Fire Home Bridge

Aplicativo auxiliar independente para Amazon Fire TV: gerenciamento de launchers, tratamento do botão HOME, diagnóstico e manutenção de memória.

**Versão:** 4.0.0  
**Nome exibido:** Fire Home Bridge  
**Application ID:** com.firehome.manager  
**Ícone:** preservado da versão-fonte aprovada.  
**Branch de validação:** migration/fire-home-manager-4.0.0

## Compilação e pacote

A compilação é feita no GitHub Actions, em runner Windows. O workflow remonta o pacote-fonte, valida seu SHA-256, aplica a identidade Android independente com applicationId com.firehome.manager, executa os testes Java e de migração, compila e confere a assinatura do APK.

1. Abra Actions.
2. Selecione Fire Home Bridge — validação e APK.
3. Execute Run workflow na branch de validação.
4. Baixe o artefato FireHomeBridge-4.0.0-Install quando todos os trabalhos terminarem com sucesso.

O pacote de instalação reúne o APK, SHA-256, instalador, reversão e instruções. A keystore original é usada para assinar a nova identidade; a chave privada não é incluída no artefato.

## Migração

A versão 4.0.0 usa uma identidade Android própria. Ela é instalada como um aplicativo novo; permissões e configurações precisam ser configuradas novamente. Não remova o mecanismo anterior até concluir os testes reais no Fire TV. O instalador deve preservar as configurações globais necessárias e preparar uma reversão.

O repositório continua chamado ProjectivyBridge para não quebrar seu endereço Git. A marca do aplicativo é Fire Home Bridge.

**Limitação conhecida:** compilação e testes automatizados não comprovam o comportamento do botão HOME em hardware Fire TV. A ausência de piscada da interface Amazon, latência e compatibilidade ampla ainda exigem teste físico nos modelos e versões de Fire OS correspondentes.


Recuperação da fonte em andamento: nenhuma compilação será publicada antes da validação integral do pacote-fonte.
