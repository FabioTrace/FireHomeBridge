# Andamento do Fire Home Bridge

**22/12/2026 · Candidata 4.0.4 · Código 47**

O [bloco 4.0.4](../CHANGELOG.md) coordena as limpezas manual e automática, reforça a proteção de atividades e serviços e permite comparar duas leituras de memória. Os testes físicos do HOME, da memória e da interface foram reunidos em [uma rodada](VALIDACAO.md) na candidata mais recente.

## Prévia anterior · 4.0.3 · Código 46

A [compilação 25](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.3-build.25) está disponível para testes. A versão 4.0.3 preserva a verificação do HOME após descartes e separa a avaliação de memória da transição do launcher. A validação física e a aprovação da versão estável continuam pendentes.

## O que já foi entregue

| Frente | Resultado | Verificação |
| --- | --- | --- |
| Projeto | Fontes Android, recursos, testes, instalador e histórico organizados na `main`. Repositório renomeado para FireHomeBridge. | [Estrutura do projeto](../README.md#projeto) |
| Compilação | As 13 suítes Java passaram no Windows. O Actions conferiu o pacote, a versão, a assinatura e o certificado de referência. | [Execução 25](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961489180) |
| Instalação | O instalador confere a integridade do APK, o dispositivo e o usuário antes da instalação. Permissões adicionais dependem de uma opção explícita. | [Testes com ADB simulado](../tools/ci/test-installer.ps1) |
| Distribuição | Os cinco arquivos da prévia correspondem aos da compilação 25. O APK avulso é idêntico ao do instalador. | [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961760340) |

## O que mudou no aplicativo

| Frente | Já disponível na prévia | Ainda falta comprovar no aparelho |
| --- | --- | --- |
| Interface | As ações do catálogo e da lista de processos se adaptam ao espaço disponível. A lista é atualizada ao voltar à tela. | Conferir cortes, sobreposição, rolagem e acesso a todas as ações pelo controle. |
| Acessibilidade | O painel diferencia Guard habilitado, conectado e pausado. O leitor mostra o estado da sessão atual e rejeita sinais de sessões encerradas. | Confirmar o estado ao pausar, reativar e reiniciar o aparelho. |
| Sistema | A primeira abertura registra a versão do sistema no aparelho. Se ela mudar, o painel sugere revisar HOME e permissões. | Conferir o aviso quando o aparelho receber uma atualização. |
| Alarme | Na API 28, o Guard acompanha mudanças externas enquanto conectado. O registro de recuperação permanece até a confirmação da restauração. | Pausar pelo app e conferir a restauração. Preservar os dados em caso de conflito. |
| HOME e launchers | Janelas duplicadas mantêm as verificações em curso. Desempenho mostra descartes, recuperações e custos das consultas na sessão do Guard. | Comparar o resultado com a tela da TV após toques isolados e em sequência. Observar flashes e aberturas tardias. |
| Memória | O modo automático revalida a pressão antes do lote e agenda uma leitura adicional após cerca de 25 s. Até a API 28, o app confere PID, prioridade e sincronizações antes do envio. | Conferir a variação de RAM disponível, a reprodução de mídia e o custo de reabrir apps. Ainda não há ganho de desempenho comprovado na TV. |

## Validação física acumulada

Usar o [roteiro no aparelho](VALIDACAO.md) com a candidata assinada mais recente. Atualizar diretamente sobre a versão 4.0.x instalada, preservando os dados. Registrar o resultado de cada item como aprovado, falhou ou inconclusivo. Os testes da 4.0.0 servem de referência para a comparação.

- [ ] Atualizar sem desinstalar e conferir dados, permissões, Acessibilidade e launcher escolhido.
- [ ] Percorrer as telas com o controle e verificar os limites dos botões.
- [ ] Testar HOME simples e em sequência a partir de outro app. Observar flashes, retornos indevidos e aberturas tardias.
- [ ] Conferir a limpeza com reprodução ativa e a retomada de aplicativos usuais.
- [ ] Pausar o mecanismo, conferir o alarme, reativar e verificar o HOME após reiniciar.
- [ ] Registrar o resultado da rodada e decidir se a versão pode ser publicada como estável.

## Trabalho de desenvolvimento em aberto

| Prioridade | Trabalho | Critério de avaliação |
| --- | --- | --- |
| 1 | **Otimizar a RAM do aparelho inteiro.** Comparar uso persistente, pressão de memória e retomada de aplicativos e serviços. | Preservar mídia, launcher, conectividade e tarefas essenciais. Comparar o ganho sustentado com o custo de reabertura. |
| 2 | **Medir a resposta do HOME.** Comparar os contadores de descarte e recuperação em sequências de toques. | Correlacionar o destino observado com o que aparece na tela. Evitar perda de toques legítimos e aberturas tardias. |
| 3 | **Revisar diagnósticos e interface.** Medir o custo de registros e separar as responsabilidades da tela principal. | Manter a navegação por controle remoto e comparar consumo com o diagnóstico ligado e desligado. |

[Histórico de versões](../CHANGELOG.md) · [Arquitetura](ARQUITETURA.md) · [Manutenção e distribuição](MANUTENCAO.md)
