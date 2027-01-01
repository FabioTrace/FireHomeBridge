# Andamento do Fire Home Bridge

## Candidata 4.0.22 · código 65

No AFTSSS, a 4.0.21 reabriu o leitor ao despertar após a devolução de READ_LOGS. Na queda do controlador, o Guard reassumiu o HOME. Com o controlador desligado e GET_USAGE_STATS negado, 2 de 4 acionamentos isolados produziram dois intents para o Projectivy. O segundo chegou 583 e 636 ms após o pedido de HOME, sem outra retomada da Amazon. Com acesso ao uso houve uma entrega por tecla nos 4 testes. A 4.0.22 usa a retomada do Projectivy na transação em curso para filtrar essa janela tardia quando o histórico não determina o primeiro plano.

## Candidata 4.0.21 · código 64

Na 4.0.20 do AFTSSS, revogar READ_LOGS não encerrou o fluxo já aberto. Após parar o leitor e tentar retomá-lo sem a permissão, o HOME funcionou pela janela de acessibilidade. A devolução de READ_LOGS seguida de suspensão e retomada não restaurou o leitor. A 4.0.21 reavalia os acessos por evento, sem consulta periódica, sem conceder permissões e sem alterar preferências ao despertar. Acessibilidade desativada ou permissão revogada ainda exige ação externa. O controlador ADB permanece opcional.

## Candidata 4.0.20 · código 63

No AFTSSS PS7718/5828, um controlador temporário pelo shell ADB recusou os pedidos HOME da Amazon antes da troca de atividade. Com o Guard isolado e 82 solicitações físicas observadas no ActivityManager, nenhuma retomada da Amazon. Houve uma troca com outro app e um trecho escuro nessa troca. A prova inicial foi executada fora do APK.

A integração opcional aceita uma sessão por vez no Guard conectado, somente no AFTSSS API 28 com o Projectivy como alvo. Requer remetente com permissão DUMP, pacote explícito e token Binder vivo. O processo externo deve aguardar confirmação antes de atuar, encerrar ao perder o vínculo com o Guard e soltar o controlador ao sair. O Guard volta ao mecanismo habitual quando o processo externo morre. Após reiniciar, o APK não obtém a identidade do shell. O controlador exige nova ativação pelo ADB. Não há mudança na lista de acessibilidade nem publicação de release.

## Candidata 4.0.19 · código 62

A captura no AFTSSS (Fire OS 7/API 28) mostrou que a tentativa `moveTaskToFront` da 4.0.18 podia retornar sem retomar o Projectivy. O Guard então esperava nova evidência da Amazon e recorria ao alarme; a gravação registrou intervalos pretos durante HOME repetido. Esta candidata remove esse caminho e volta a usar o alarme limitado no API 28. Código congelado até a comparação física da candidata; nenhuma release será publicada sem autorização.

## Candidata 4.0.12 · código 55

Substituição exclusiva da identidade visual pela imagem fornecida pelo usuário. Mantidos o banner 16:9, o layout, o motor HOME, a política de RAM e a atualização interna da 4.0.11. O Android exige ícone pequeno monocromático nas notificações; a notificação colorida usa a mesma imagem do aplicativo. Conferir aparência e cache de ícones no aparelho.

## Candidata 4.0.11 · código 54

Consolidação dos requisitos das 4.0.0–4.0.10. A 4.0.4 abriu o Projectivy diretamente após habilitar acessibilidade; rollback persistiu. A 4.0.6 também apresentou HOME repetido parando na Amazon; a 4.0.7 acrescentou mudanças de flags, token, foco e consulta de uso, posteriormente relatadas como regressão. A candidata restaura os componentes de abertura da 4.0.6 sem descartar a confirmação de primeiro plano ordenada. A 4.0.10 não alterou HOME/RAM; restaurado o visual da 4.0.9, preservando aviso de atualização e catálogo. A falha real de atualização ainda não foi isolada no aparelho; preservada a validação de certificado e acrescentada sessão de instalação com resultado explícito e alternativa de instalação. Não há confirmação física de eliminação do glitch ou de ganho de RAM.

## Candidata 4.0.10 · código 53

Falha de atualização relatada na 4.0.8 para 4.0.9. APKs anteriores conferidos com o certificado original; a origem exata no aparelho não foi registrada. Nova leitura do certificado usa a API moderna, fallback legado e verificação criptográfica de todos os arquivos assinados v1 se ambas omitirem metadados. Não desativar a assinatura. A primeira instalação da correção pode exigir ADB. Atualizações futuras são anunciadas em primeiro plano sem tarefas recorrentes. Interface e catálogo revisados; HOME/RAM inalterados.

## Candidata 4.0.9 · código 52

Corrige fuga de foco nas extremidades e remove navegação circular na barra. A pausa geral persistente não sobrescreve as preferências HOME/RAM. Cancela novas ações, restaura o ajuste de alarme conforme o mecanismo de recuperação existente e conserva a conexão de acessibilidade para retomada. Um encerramento já entregue ao sistema não é reversível. O gerenciador continua disponível para configuração, exportação e atualização manual. Interface com textos reduzidos.

## Candidata 4.0.8 · código 51

Atualização manual pela aba Início, inclusive prévias, com assinatura original, SHA-256 e código superior. Usa o instalador do sistema e cache separado do catálogo. Ao subir ou pressionar Voltar no conteúdo, preserva a aba ativa e retorna o foco à barra; um segundo Voltar na aba ativa sai do gerenciador. Nenhuma alteração na política HOME/RAM da 4.0.7, cuja validação física continua pendente.

## Candidata 4.0.7 · código 50

A validação física da 4.0.6 relatou persistência do glitch e permanência na Amazon após HOME repetido. A candidata separa estado de primeiro plano e recuperação explícita, permite confirmar a chegada por foco de entrada e elimina as flags conflitantes somente no HOME do Projectivy. Registros exportáveis e troca lateral de abas foram acrescentados sem novas permissões. As políticas de RAM não foram afrouxadas sem novas medições.

Após reproduzir a falha, abra Registros e selecione Exportar registros (.TXT). O arquivo fica no diretório externo específico do aplicativo, sem upload automático; em API 28 pode ser copiado via ADB de /sdcard/Android/data/com.firehome.manager/files/FireHomeBridge-registros.txt. A opção Salvar como usa o seletor de documentos quando disponível. O histórico persistente é separado do buffer detalhado da sessão; exporte antes de reiniciar. Não publique arquivos de diagnóstico sem revisar os nomes de pacotes e o histórico.

## Candidata 4.0.6 · código 49

Revisão de estabilidade baseada na prévia 4.0.5. Não alterar o pacote, a chave, as permissões, os limites de RAM calibrados nem a primeira tentativa rápida da API 28. Prioridades: HOME repetido sem retorno à Amazon, ausência de reaberturas e rollback involuntário, memória disponível sustentada, três apps recentes protegidos e operações de launchers consistentes.

A validação no aparelho deve comparar a candidata com a referência 4.0.0 e a prévia 4.0.5: HOME isolado a partir de outro app, sequência rápida, navegação no launcher e seleção imediata, observação de eventos tardios, RAM disponível/PSS e retomada de apps, instalação/remoção de um launcher secundário e persistência após reinício. Não usar contagens de solicitações de encerramento como prova de ganho de RAM.

Revisão adicional: confirmar o estado recente antes de repetir, não atrasar a primeira abertura, preservar a distinção entre janela de HOME e janela de outro componente Amazon, não reutilizar a mesma evidência em sinais de origens distintas e liberar avaliações de RAM por conclusão do trabalhador, sem polling. As flags da atividade, a calibração e a proteção dos três recentes permanecem conservadoras até a comparação física. O Android ainda pode encerrar processos por conta própria.

**29/12/2026 · Prévia 4.0.5 · Código 48**

A [compilação 29](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.5-build.29) protege os três apps mais recentes, evita reaberturas durante a navegação e confere as alterações no catálogo de launchers. A [validação física acumulada](VALIDACAO.md) e a aprovação da versão estável continuam pendentes.

## O que já foi entregue

| Frente | Resultado | Verificação |
| --- | --- | --- |
| Projeto | Fontes Android, recursos, testes, instalador e histórico organizados na `main`. Repositório renomeado para FireHomeBridge. | [Estrutura do projeto](../README.md#projeto) |
| Compilação | As 17 suítes Java passaram no Windows. O Actions conferiu o pacote, a versão, a assinatura e o certificado de referência. | [Execução 29](https://github.com/FabioTrace/FireHomeBridge/actions/runs/52466762671) |
| Instalação | O instalador confere a integridade do APK, o dispositivo e o usuário antes da instalação. Permissões adicionais dependem de uma opção explícita. | [Testes com ADB simulado](../tools/ci/test-installer.ps1) |
| Distribuição | Os cinco arquivos da prévia correspondem aos da compilação 29. O APK avulso é idêntico ao do instalador. | [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/52467082015) |

## O que mudou no aplicativo

| Frente | Já disponível na prévia | Ainda falta comprovar no aparelho |
| --- | --- | --- |
| Interface | As ações do catálogo e da lista de processos se adaptam ao espaço disponível. A lista é atualizada ao voltar à tela. | Conferir cortes, sobreposição, rolagem e acesso a todas as ações pelo controle. |
| Acessibilidade | O painel diferencia Guard habilitado, conectado e pausado. O leitor mostra o estado da sessão atual e rejeita sinais de sessões encerradas. | Confirmar o estado ao pausar, reativar e reiniciar o aparelho. |
| Sistema | A primeira abertura registra a versão do sistema no aparelho. Se ela mudar, o painel sugere revisar HOME e permissões. | Conferir o aviso quando o aparelho receber uma atualização. |
| Alarme | Na API 28, o Guard acompanha mudanças externas enquanto conectado. O registro de recuperação permanece até a confirmação da restauração. | Pausar pelo app e conferir a restauração. Preservar os dados em caso de conflito. |
| HOME e launchers | O Guard interrompe repetições ao detectar navegação. O catálogo diferencia preferência e destino disponível e permite retomar ou descartar o APK pendente. | Comparar o resultado com a tela da TV após toques isolados e em sequência. Observar flashes e aberturas tardias. |
| Memória | A proteção dos três apps mais recentes vale para as duas modalidades de limpeza. Os lotes não se sobrepõem. Até a API 28, é possível comparar o PSS de duas análises. Nas APIs 29 a 33, a seleção protege atividades e serviços em primeiro plano observados. | Conferir a variação de RAM disponível, a reprodução de mídia e o custo de reabrir apps. Ainda não há ganho de desempenho comprovado na TV. |

## Validação física acumulada

Usar o [roteiro no aparelho](VALIDACAO.md) com a candidata assinada mais recente. Atualizar diretamente sobre a versão 4.0.x instalada, preservando os dados. Registrar o resultado de cada item como aprovado, falhou ou inconclusivo. Os testes da 4.0.0 servem de referência para a comparação.

- [ ] Atualizar sem desinstalar e conferir dados, permissões, Acessibilidade e launcher escolhido.
- [ ] Percorrer as telas com o controle e verificar os limites dos botões.
- [ ] Testar HOME simples e em sequência a partir de outro app. Observar flashes, retornos indevidos e aberturas tardias.
- [ ] Conferir a ordem dos três apps, reprodução ativa e retomada dos aplicativos usuais.
- [ ] Navegar sem pressa após HOME. Conferir cancelamento e confirmação de instalação e remoção com um launcher secundário.
- [ ] Pausar o mecanismo, conferir o alarme, reativar e verificar o HOME após reiniciar.
- [ ] Registrar o resultado da rodada e decidir se a versão pode ser publicada como estável.

## Trabalho de desenvolvimento em aberto

| Prioridade | Trabalho | Critério de avaliação |
| --- | --- | --- |
| 1 | **Otimizar a RAM do aparelho inteiro.** Comparar uso persistente, pressão de memória e retomada de aplicativos e serviços. | Preservar mídia, launcher, conectividade e tarefas essenciais. Comparar o ganho sustentado com o custo de reabertura. |
| 2 | **Medir a resposta do HOME.** Comparar os contadores de descarte e recuperação em sequências de toques. | Correlacionar o destino observado com o que aparece na tela. Evitar perda de toques legítimos e aberturas tardias. |
| 3 | **Revisar diagnósticos e interface.** Medir o custo de registros e separar as responsabilidades da tela principal. | Manter a navegação por controle remoto e comparar consumo com o diagnóstico ligado e desligado. |

[Histórico de versões](../CHANGELOG.md) · [Arquitetura](ARQUITETURA.md) · [Manutenção e distribuição](MANUTENCAO.md)
