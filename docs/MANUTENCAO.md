# Manutenção e distribuição

## Preparar uma revisão

Edite a versão e o código em [ProductIdentity.java](../app/src/main/java/com/firehome/manager/ProductIdentity.java). Atualize as notas e abra uma proposta de alteração para a `main`. Confira os testes no [workflow](../.github/workflows/fire-home-manager.yml). Mantenha alterações de comportamento separadas de reorganizações de arquivos.

As fontes são arquivos normais do Git. O formato de objetos deste repositório é SHA-256. O workflow baixa o commit exato em Windows e confere cada arquivo contra sua entrada na árvore. O índice gerado no artefato corresponde a esse commit. Não há pacote de fontes para remontar.

## GitHub Actions

Os workflows conferem o identificador do repositório antes de assinar o APK ou publicar uma prévia. Os endereços usados na execução acompanham o nome atual do repositório. O alias da chave e os caminhos locais de instalações anteriores continuam válidos.

O workflow prepara JDK 17, compila os testes Java com destino Java 8 e executa cada classe com sufixo Test. A compilação Android usa SDK 36, Build Tools 36.0.0, AAPT2, D8 e zipalign. O pacote exige API 25 ou superior e declara API alvo 36. Essa faixa não representa uma lista de aparelhos validados.

Pull requests destinados à main verificam o projeto sem assinar. Nas compilações da `main` do repositório original, apenas a etapa de assinatura recebe os segredos `PROJECTIVY_BRIDGE_KEYSTORE_BASE64` e `PB_KEYSTORE_PASS`. A chave temporária é removida ao final dessa etapa. O apksigner confere a assinatura e o certificado contra a [referência](../config/CERTIFICADO-REFERENCIA-SHA256.txt). Nunca substitua a chave para resolver uma falha de compilação.

O artefato fica disponível durante 30 dias. Contém o APK, o instalador ZIP, os dois arquivos de verificação e o índice das fontes. A publicação de uma versão estável exige decisão separada após a [validação](VALIDACAO.md). Use os mesmos binários verificados na execução aprovada.

## Publicar uma prévia

A [publicação de prévias](../.github/workflows/preview.yml) é manual. A integração de código na `main` gera um artefato para revisão. A publicação exige os passos a seguir.

1. Selecione uma compilação assinada que passou no evento de envio à `main`. Confirme o certificado, o APK e o instalador. Registre o ID da execução, o commit e o ID do artefato.
2. Atualize [config/preview.json](../config/preview.json) com a revisão escolhida e os três hashes SHA-256. Eles identificam o arquivo externo do Actions, o APK e o ZIP de instalação. O campo `run` é o ID da execução no endereço do GitHub, diferente do número sequencial mostrado na página.
3. Após integrar o arquivo, abra **Actions → Publicar prévia verificada → Run workflow**. Escolha `main` e informe o mesmo ID em `run_id`.
4. Confira os cinco arquivos publicados, a tag e o estado de prévia. Atualize os links do README e do histórico para os downloads verificados.

O publicador confere a execução, a origem, o commit e os hashes. A tag aponta para o commit que gerou os binários. O processo reutiliza os arquivos assinados e não recebe a chave. A prévia 4.0.1, compilação 16, foi publicada na branch de preparação antes da integração na `main`. O registro dessa publicação foi preservado. Uma nova prévia exige uma nova execução elegível.

## Histórico

A `main` concentra o desenvolvimento atual. Use as tags para consultar as versões publicadas. Os [documentos antigos](history) preservam a nomenclatura e os procedimentos da época.

| Referência | Conteúdo |
| --- | --- |
| [4.0.5 · compilação 29](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.5-build.29) | [Prévia assinada](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.5-build.29) · [Verificação dos arquivos](https://github.com/FabioTrace/FireHomeBridge/actions/runs/52467082015) |
| [4.0.4 · compilação 27](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.4-build.27) | [Prévia assinada](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.4-build.27) · [Verificação dos arquivos](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50965945237) |
| [4.0.3 · compilação 25](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.3-build.25) | [Prévia assinada](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.3-build.25) · [Verificação dos arquivos](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961760340) |
| [4.0.2 · compilação 21](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.2-build.21) | [Fontes da prévia publicada](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.2-build.21) · [Verificação dos arquivos](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50950965445) |
| [4.0.1 · compilação 16](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.1-build.16) | Fontes do APK de teste |
| [4.0.0 · compilação 14](https://github.com/FabioTrace/FireHomeBridge/tree/v4.0.0-build.14) | Migração da identidade Android e scripts anteriores |
| [Publicação da 4.0.0](https://github.com/FabioTrace/FireHomeBridge/commit/c9f12f74f3807036c02f6817cf9fef85a5591b63a26005933299238f3a24fa8b) | Rotina histórica de publicação da compilação 14 |
| [Base anterior da main](https://github.com/FabioTrace/FireHomeBridge/commit/e0e84bb032a0adf1769078e999cd846e56ede78523ec5f5b851dbb81bed5e82d) | Gerador da linha 3.0.0-beta2 |
| [Preparação da beta2](https://github.com/FabioTrace/FireHomeBridge/commit/39edaaa29e9110968a1b9a1dbde2fb2518057b525c8ae0c900aed61239ae0147) | Arquivo de preparação conservado para consulta histórica |
