# Andamento do Fire Home Bridge

**29/12/2026 · Candidata 4.0.5 · Código 48**

O novo bloco protege os três últimos apps, evita reaberturas durante a navegação e verifica o resultado das operações do catálogo. As referências de distribuição abaixo correspondem à última prévia publicada.

**Prévia anterior 4.0.4 · Código 47**

A [compilação 27](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.4-build.27) coordena as limpezas manual e automática e permite comparar o consumo dos apps listados em aparelhos com acesso ao PSS. A [validação física acumulada](VALIDACAO.md) e a aprovação da versão estável continuam pendentes.

## O que já foi entregue

| Frente | Resultado | Verificação |
| --- | --- | --- |
| Projeto | Fontes Android, recursos, testes, instalador e histórico organizados na `main`. Repositório renomeado para FireHomeBridge. | [Estrutura do projeto](../README.md#projeto) |
| Compilação | As 14 suítes Java passaram no Windows. O Actions conferiu o pacote, a versão, a assinatura e o certificado de referência. | [Execução 27](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50965695837) |
| Instalação | O instalador confere a integridade do APK, o dispositivo e o usuário antes da instalação. Permissões adicionais dependem de uma opção explícita. | [Testes com ADB simulado](../tools/ci/test-installer.ps1) |
| Distribuição | Os cinco arquivos da prévia correspondem aos da compilação 27. O APK avulso é idêntico ao do instalador. | [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50965945237) |

## O que mudou no aplicativo

| Frente | Já disponível na prévia | Ainda falta comprovar no aparelho |
| --- | --- | --- |
| Interface | As ações do catálogo e da lista de processos se adaptam ao espaço disponível. A lista é atualizada ao voltar à tela. | Conferir cortes, sobreposição, rolagem e acesso a todas as ações pelo controle. |
| Acessibilidade | O painel diferencia Guard habilitado, conectado e pausado. O leitor mostra o estado da sessão atual e rejeita sinais de sessões encerradas. | Confirmar o estado ao pausar, reativar e reiniciar o aparelho. |
| Sistema | A primeira abertura registra a versão do sistema no aparelho. Se ela mudar, o painel sugere revisar HOME e permissões. | Conferir o aviso quando o aparelho receber uma atualização. |
| Alarme | Na API 28, o Guard acompanha mudanças externas enquanto conectado. O registro de recuperação permanece até a confirmação da restauração. | Pausar pelo app e conferir a restauração. Preservar os dados em caso de conflito. |
| HOME e launchers | Janelas duplicadas mantêm as verificações em curso. Desempenho separa os descartes do leitor e do Guard e indica a maior demora na entrega do sinal. | Comparar o resultado com a tela da TV após toques isolados e em sequência. Observar flashes e aberturas tardias. |
| Memória | O painel mostra os motivos da avaliação automática. Os lotes não se sobrepõem. Até a API 28, é possível comparar o PSS de duas análises. Nas APIs 29 a 33, a seleção protege atividades e serviços em primeiro plano observados. | Conferir a variação de RAM disponível, a reprodução de mídia e o custo de reabrir apps. Ainda não há ganho de desempenho comprovado na TV. |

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
