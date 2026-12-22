# Fire Home Bridge

[![Compilação e testes](https://github.com/FabioTrace/FireHomeBridge/actions/workflows/fire-home-manager.yml/badge.svg?branch=main)](https://github.com/FabioTrace/FireHomeBridge/actions/workflows/fire-home-manager.yml)

Escolha qual launcher abrir com o botão **HOME** do Fire TV, confira o estado do serviço de Acessibilidade e gerencie os aplicativos em segundo plano. O Fire Home Bridge é um aplicativo Android.

## Baixar a prévia 4.0.3

**[Baixar APK](https://github.com/FabioTrace/FireHomeBridge/releases/download/v4.0.3-build.25/FireHomeBridge-4.0.3.apk)** · **[Baixar instalador para Windows](https://github.com/FabioTrace/FireHomeBridge/releases/download/v4.0.3-build.25/FireHomeBridge-4.0.3-Install.zip)** · [Notas e hashes SHA-256](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.3-build.25)

Versão de teste · código 46 · [compilação 25](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961489180) · [mudanças da versão](CHANGELOG.md)

**[Ver andamento do projeto e tarefas pendentes](docs/ANDAMENTO.md)**

| Estado | Fire Home Bridge 4.0.3 |
| --- | --- |
| Entregue | APK assinado e instalador. O HOME mantém a verificação após janelas duplicadas. A limpeza automática aguarda a transição, confere a pressão novamente e acompanha a RAM após o lote. |
| A validar no Fire TV | Atualização, navegação pelo controle, HOME, limpeza de memória, pausa e reinício. |
| Próximas melhorias | Medir a pressão de memória e a retomada dos apps, ajustar a limpeza com base nos resultados e comparar a resposta do HOME. |

### Instalar ou atualizar

1. **Escolha um dos downloads.** Use o APK para instalar diretamente no Fire TV ou o pacote para Windows se preferir instalar pelo ADB. O ZIP já contém o mesmo APK. Confira o SHA-256 do arquivo escolhido.
2. **Preserve a instalação atual.** Se já usa a 4.0.0, 4.0.1 ou 4.0.2, instale a 4.0.3 por cima. Essas versões usam o pacote `com.firehome.manager`. Se ainda usa `tv.dumbtv.home`, pause o Guard antigo e confira a restauração do alarme antes de migrar.
3. **No Windows**, extraia o ZIP, execute `INSTALAR-FIRE-HOME-BRIDGE.bat` e informe o IPv4 exibido pelo Fire TV. Veja as [instruções de instalação](tools/windows/LEIA-ME.txt) para configurar as permissões opcionais.
4. **Na TV**, escolha o launcher, confira se o Guard está conectado e teste o HOME. O instalador preserva os serviços de Acessibilidade. Uma primeira instalação pode exigir configuração adicional.

O launcher escolhido é instalado separadamente. Para testar esta prévia, siga o [roteiro de validação no aparelho](docs/VALIDACAO.md).

## Projeto

| Diretório | Conteúdo |
| --- | --- |
| [app/src/main](app/src/main) | Código Java, manifesto e recursos Android |
| [app/src/test](app/src/test) | Testes das regras de funcionamento |
| [tools/ci](tools/ci) | Conferência das fontes, testes e geração dos pacotes |
| [tools/windows](tools/windows) | Instalador ADB para Windows |
| [config](config) | Referência do certificado e identificação da prévia |
| [docs](docs) | Arquitetura, validação, manutenção e histórico |

[Arquitetura](docs/ARQUITETURA.md) · [Manutenção e distribuição](docs/MANUTENCAO.md) · [Versões anteriores](https://github.com/FabioTrace/FireHomeBridge/releases) · [Avisos de terceiros](THIRD_PARTY_NOTICES.txt)
