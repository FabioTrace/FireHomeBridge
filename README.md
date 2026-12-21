# Fire Home Bridge

Aplicativo Android para escolher um launcher no Fire TV, acompanhar o funcionamento do HOME e gerenciar a memória. O repositório mantém o nome histórico ProjectivyBridge.

**Em preparação · 4.0.1 (44)**

A versão de referência para comparar os testes é a [prévia 4.0.0, compilação 14](https://github.com/FabioTrace/ProjectivyBridge/releases/tag/v4.0.0-build.14). A aprovação automática de uma compilação ainda exige validação no aparelho antes da publicação estável.

## Instalação

1. Abra as [versões publicadas](https://github.com/FabioTrace/ProjectivyBridge/releases). Para testar uma compilação de desenvolvimento, use o artefato de uma [execução assinada](https://github.com/FabioTrace/ProjectivyBridge/actions/workflows/fire-home-manager.yml).
2. Confira o SHA-256 do arquivo baixado. Para Windows com ADB, extraia o pacote que termina em `-Install.zip` e execute `INSTALAR-FIRE-HOME-BRIDGE.bat`. As [instruções](tools/windows/LEIA-ME.txt) explicam as permissões opcionais.
3. Confira o launcher, o estado do Guard e o HOME no aparelho. Veja o [roteiro de validação](docs/VALIDACAO.md).

A 4.0.1 atualiza `com.firehome.manager` sem exigir a remoção da 4.0.0. A linha antiga `tv.dumbtv.home` usa outro pacote. Antes de migrar de uma versão antiga, desative o Guard anterior de forma controlada e confira o estado do alarme. Não apague dados durante a migração.

## Projeto

| Diretório | Conteúdo |
| --- | --- |
| [app/src/main](app/src/main) | Manifesto, fontes Java e recursos Android |
| [app/src/test](app/src/test) | Testes que rodam no JDK, sem emulador |
| [tools/ci](tools/ci) | Conferência das fontes, testes, compilação e distribuição |
| [tools/windows](tools/windows) | Instalador ADB para Windows |
| [config](config) | Impressão digital pública do certificado |
| [docs](docs) | Arquitetura, validação, manutenção e histórico |

Consulte as [mudanças](CHANGELOG.md), a [arquitetura](docs/ARQUITETURA.md), a [rotina de manutenção](docs/MANUTENCAO.md) e os [avisos de terceiros](THIRD_PARTY_NOTICES.txt). O aplicativo não distribui launchers de terceiros no próprio pacote.
