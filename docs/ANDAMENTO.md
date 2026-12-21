# Andamento do Fire Home Bridge

**21/12/2026 · Prévia 4.0.1 · Código 44**

O [APK publicado](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.1-build.16) está disponível para testes. A próxima decisão é validar a atualização da 4.0.0 no Fire TV. A versão estável continua pendente.

## O que já foi entregue

| Frente | Resultado | Verificação |
| --- | --- | --- |
| Projeto | Fontes Android, recursos, testes, instalador e histórico organizados na `main`. Repositório renomeado para FireHomeBridge. | [Estrutura do projeto](../README.md#projeto) |
| Compilação | O GitHub Actions executa oito suítes Java em Windows, compila o app, verifica a assinatura original e confere os hashes. | [Execução 19 após a renomeação](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50899528016) |
| Instalação | O instalador confere a integridade do APK, o dispositivo e o usuário antes da instalação. Permissões adicionais dependem de uma opção explícita. | [Testes com ADB simulado](../tools/ci/test-installer.ps1) |
| Distribuição | APK, instalador ZIP, dois arquivos SHA-256 e índice das fontes publicados juntos. A publicação de prévias é manual. | [Compilação 16 que gerou os downloads](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50893256149) |

## O que mudou no aplicativo

| Frente | Já disponível na prévia | Ainda falta comprovar no aparelho |
| --- | --- | --- |
| Interface | Os botões do catálogo se distribuem em linhas. O foco muda a borda e a cor sem ampliar os botões. | Conferir cortes, sobreposição, rolagem e acesso a todas as ações pelo controle. |
| Acessibilidade | O painel diferencia Guard habilitado, conectado e pausado. O leitor deixou de enviar um aviso duplicado de estado. | Confirmar que os indicadores acompanham a conexão real, inclusive após reiniciar. |
| Alarme | A restauração preserva o registro até confirmar o valor original. Há [testes de falha e recuperação](../app/src/test/java/com/firehome/manager/AlarmRecoveryTest.java). | Pausar pelo app e conferir a restauração no sistema. Preservar os dados se houver divergência. |
| HOME e launchers | Seleção de launcher, opção de recuperação e tentativas limitadas já existiam. A prévia preserva a política de tentativas. | Observar a tela e o destino final em toques isolados e repetidos. Verificar também o launcher de recuperação. |
| Memória | A limpeza seletiva e a proteção de processos já existiam na 4.0.0. A 4.0.1 mantém a mesma política. | Comparar fluidez, tempo de reabertura e consumo com a versão anterior. Ainda não há ganho de desempenho demonstrado para a prévia. |

## Para concluir a validação da 4.0.1

Usar o [roteiro no aparelho](VALIDACAO.md) com a compilação 16. Registrar o resultado de cada item como aprovado, falhou ou inconclusivo. Os testes da 4.0.0 servem de referência para a comparação.

- [ ] Atualizar sem desinstalar e conferir dados, permissões, Acessibilidade e launcher escolhido.
- [ ] Percorrer as telas com o controle e verificar os limites dos botões.
- [ ] Testar HOME simples e em sequência a partir de outro app. Observar flashes, retornos indevidos e aberturas tardias.
- [ ] Conferir a limpeza com reprodução ativa e a retomada de aplicativos usuais.
- [ ] Pausar o mecanismo, conferir o alarme, reativar e verificar o HOME após reiniciar.
- [ ] Registrar o resultado da rodada e decidir se a versão pode ser publicada como estável.

## Trabalho de desenvolvimento em aberto

A ordem abaixo é uma proposta. Cada mudança deve ser avaliada separadamente para identificar o que realmente melhorou.

| Prioridade | Trabalho | Como avaliar o resultado |
| --- | --- | --- |
| 1 | **Corrigir o diagnóstico de RAM.** Distinguir consulta indisponível, mudança de prioridade, processo ausente, mesmo processo e processo reiniciado. | A limpeza manual e a automática devem indicar resultado inconclusivo quando a observação falhar. |
| 2 | **Otimizar a RAM do aparelho inteiro.** Comparar aplicativos e serviços por pressão de memória, consumo persistente, frequência de retorno e custo de reabertura. | Melhorar ou preservar abertura e retomada sem interromper mídia, launcher, conectividade ou tarefas essenciais. Medir se o ganho permanece após a limpeza. |
| 3 | **Melhorar a confirmação do HOME.** Distinguir o launcher escolhido, o de recuperação e um destino desconhecido. Revisar toques consecutivos e eventos atrasados. | Um destino desconhecido deve ficar inconclusivo. Comparar latência e falhas com o mesmo cenário, sem perder toques legítimos. |
| 4 | **Revisar os diagnósticos e a manutenção.** Verificar opções experimentais, limitar o custo dos registros e separar gradualmente as responsabilidades da tela principal. | Exibir somente estados verificáveis, manter a navegação pelo controle e medir o consumo do diagnóstico ligado e desligado. |

[Histórico de versões](../CHANGELOG.md) · [Arquitetura](ARQUITETURA.md) · [Manutenção e distribuição](MANUTENCAO.md)
