# Manutenção e distribuição

## Preparar uma revisão

Edite a versão e o código em [ProductIdentity.java](../app/src/main/java/com/firehome/manager/ProductIdentity.java). Atualize as notas e confira a lista de branches autorizadas no [workflow](../.github/workflows/fire-home-manager.yml). Mantenha alterações de comportamento separadas de reorganizações de arquivos.

As fontes são arquivos normais do Git. O formato de objetos deste repositório é SHA-256. O workflow baixa o commit exato em Windows e confere cada arquivo contra sua entrada na árvore. O índice gerado no artefato corresponde a esse commit. Não há pacote de fontes para remontar.

## GitHub Actions

O workflow prepara JDK 17, compila os testes Java com destino Java 8 e executa cada classe com sufixo Test. A compilação Android usa SDK 36, Build Tools 36.0.0, AAPT2, D8 e zipalign. O pacote exige API 25 ou superior e declara API alvo 36. Essa faixa não representa uma lista de aparelhos validados.

Pull requests destinados à main verificam o projeto sem assinar. Nos envios às branches autorizadas do repositório original, apenas a etapa de assinatura recebe os segredos `PROJECTIVY_BRIDGE_KEYSTORE_BASE64` e `PB_KEYSTORE_PASS`. A chave temporária é removida ao final dessa etapa. O apksigner confere a assinatura e o certificado contra a [referência](../config/CERTIFICADO-REFERENCIA-SHA256.txt). Nunca substitua a chave para resolver uma falha de compilação.

O artefato fica disponível durante 30 dias. Contém o APK, o instalador ZIP, os dois arquivos de verificação e o índice das fontes. A publicação de uma Release exige decisão separada após a [validação](VALIDACAO.md). Use os mesmos binários verificados na execução aprovada.

## Histórico

[Documentos de versões anteriores](history) são registros de época. Os scripts antigos de geração local e cadastro de segredos continuam disponíveis na [tag de origem](https://github.com/FabioTrace/ProjectivyBridge/tree/v4.0.0-build.14).
