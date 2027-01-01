# Histórico de versões

## 4.0.22 · código 65 · candidata

- No Fire OS 7, o Guard evita abrir o Projectivy novamente quando uma janela atrasada da Amazon chega sem confirmação do histórico de uso. A proteção exige a retomada do Projectivy no mesmo acionamento. Outro pedido de HOME ou a retomada de outra atividade invalida essa evidência.

## 4.0.21 · código 64 · candidata

- O Guard confere acessos ao conectar, despertar, abrir o gerenciador e reassumir o HOME. Se a leitura de logs voltar a ser permitida, reabre o leitor habilitado sem reiniciar a TV. Preserva a pausa e a sessão de HOME direto.
- O leitor interrompe uma sessão já aberta ao detectar a revogação de READ_LOGS. O painel e o diagnóstico indicam acessos auxiliares ausentes.

## 4.0.20 · código 63 · candidata

- AFTSSS com API 28 e Projectivy como destino ativo pode delegar o HOME a um controlador de teste iniciado via ADB. O Guard interrompe os próprios pedidos durante a sessão. Ao encerrar o processo do controlador, a morte do Binder reativa a leitura normal conforme as preferências.
- O APK sozinho continua usando o caminho anterior. A sessão não é persistida. O controlador externo depende de ADB autorizado e não integra o APK.

## 4.0.19 · código 62 · candidata

- HOME no Fire OS 7: remove a tentativa de `moveTaskToFront`. No AFTSSS, o retorno da chamada não trouxe o Projectivy ao primeiro plano; o Guard esperou a confirmação da Amazon e recorreu ao alarme, com intervalos de tela preta observados na captura física.
- Remove `REORDER_TASKS` e o cache de taskId introduzidos na 4.0.18. Mantém a confirmação por retomada de Activity, a política limitada de alarme e as demais proteções contra sinais atrasados.
- Correção candidata; a repetição com controle remoto nesta versão ainda precisa ser validada.

## 4.0.12 · código 55 · candidata

- Identidade visual: imagem fornecida pelo usuário no ícone do app, ícone redondo, cabeçalho, banner 16:9 e ícone colorido da notificação. A barra de status usa uma silhueta monocromática compatível com Android.
- Recursos WebP compactos, 192 × 192 e 320 × 180. Removidos os desenhos anteriores do ícone e do banner.
- HOME, RAM, navegação, atualizador, permissões e assinatura mantidos.

## 4.0.11 · código 54 · candidata

- HOME: restaura as flags da atividade, o token de alarme e os eventos de acessibilidade da 4.0.6; elimina consultas de uso na chegada de sinais antecipados e confirmações por foco. Mantém rejeição de eventos atrasados e recuperação independente quando existe um novo sinal válido sobre a Amazon. Sem promessa de eliminar o rollback sem validação no aparelho.
- Interface: recupera tema, ícone, banner, cores, tipografia, atalhos e disposição da 4.0.9. Preserva correção de foco, retorno à aba ativa, pausa persistente, textos concisos, aviso de atualização e catálogo ampliado.
- Atualizador: mantém SHA-256, código superior, pacote e certificado original, com leitura de assinatura compatível da 4.0.10. Transfere o APK validado para uma sessão do PackageInstaller com confirmação do usuário; registra resultados e permite cancelar/repetir, ou usar o instalador alternativo. Consulta em primeiro plano separada das tarefas locais; sem consulta automática durante pausa.
- RAM: mantém integralmente a política de limpeza, a proteção dos três apps recentes e o cancelamento de operações durante a pausa. Exportação de diagnósticos preservada.

## 4.0.10 · código 53 · candidata

- Atualizador: leitura separada dos certificados, compatibilidade GET_SIGNATURES no Fire OS 7 e verificação independente v1 quando o sistema omite os dados. O certificado original e SHA-256 continuam obrigatórios. Divergências não são aceitas.
- Aviso de nova versão no cabeçalho e no botão Início. Consulta somente ao abrir o gerenciador, com cache de seis horas (15 minutos após falha); sem serviço, polling ou download automático.
- Nova identidade visual vetorial, tema escuro neutro, foco de alto contraste, cartões e tipografia mais limpos, ações principais agrupadas e espaçamento adaptável.
- Catálogo: Luncher, Glass Launcher, TV Launcher (Pixel), TV Launcher (tvOS), LTvLauncher e Arc Launcher, a partir dos repositórios dos desenvolvedores. Seleção do APK completo, verificação de SHA-256, tamanho e pacote; o instalador Android confirma a instalação.
- Motor HOME, política RAM, permissões e assinatura preservados. Testes de regressão e validação física do atualizador/UI pendente.

## 4.0.9 · código 52 · candidata

- Navegação lateral restrita à linha do conteúdo; nas extremidades o foco permanece no controle. Abas não circulam entre Início e Registros.
- Pausar/Retomar Bridge no Início. A pausa é persistente e suspende HOME, leitor, alarmes pendentes, limpeza manual/automática e atualização periódica das métricas. Preferências individuais, dados e permissões são preservados. Instalação de atualizações e exportação por solicitação continuam disponíveis.
- Rótulos e mensagens revisados em todas as abas. Detalhes técnicos mantidos em Configurações e Registros.
- Sem mudança na estratégia de redirecionamento HOME ou na política de RAM quando ativo. Testes de limites de foco e cancelamento de trabalho de RAM; validação no aparelho pendente.

## 4.0.8 · código 51 · candidata

- Início: botão Atualizar Fire Home Bridge. Consulta manual às releases oficiais, incluindo prévias, compara versões numéricas e solicita confirmação antes de baixar.
- Download HTTPS limitado; exige tamanho e SHA-256 publicados, pacote e versão exatos, código superior, API compatível e certificado original tanto no APK quanto no app instalado. O Android ainda confirma e verifica a instalação. Sem instalação silenciosa, permissões novas ou consultas periódicas.
- Cache de atualização separado do instalador de launchers, com retomada ou descarte após cancelamento. O usuário autoriza a instalação de fontes desconhecidas, se necessário.
- Navegação: ao subir do primeiro controle do conteúdo ou pressionar Voltar, o foco retorna à aba ativa, sem reconstruir a página. Voltar novamente na aba ativa sai do gerenciador. Páginas novas iniciam no topo; restauração mantém a aba selecionada.
- Nenhuma alteração no motor HOME ou na política de RAM. Testes de seleção, integridade, versão, pacote, certificado e navegação; validação física da instalação e do foco pendente.

## 4.0.7 · código 50 · candidata

- O estado de primeiro plano confirmado fica separado do orçamento automático do HOME. Um novo sinal válido sobre a Amazon pode iniciar uma recuperação independente, com limite de frequência e sem reiniciar a sequência por um evento atrasado. Consultas de uso só são ampliadas quando há ambiguidade ou uma tentativa pendente. O foco de entrada do launcher selecionado pode confirmar chegada quando a janela não foi notificada, sem ler conteúdo de acessibilidade.
- O caminho HOME do Projectivy não solicita mais CLEAR_TOP nem RESET_TASK_IF_NEEDED. Mantidos o acionamento rápido na API 28, a abertura manual e o comportamento anterior de outros launchers. A preservação real da posição depende também do Projectivy e precisa de validação física.
- Registros: exportação TXT local em diretório específico do app e opção Salvar como. Inclui histórico, buffer limitado de decisões HOME/RAM, estado, versão, latência e amostra de memória solicitada pelo usuário. Nenhum upload automático, nenhuma nova permissão; nomes de pacotes podem aparecer.
- Setas esquerda/direita na barra de abas mudam a página sem OK; os controles dentro do conteúdo mantêm seu comportamento. A análise de Desempenho é adiada brevemente para evitar iniciar varreduras ao atravessar a barra.
- Mantidas a assinatura, o pacote e a política de proteção dos três apps recentes da 4.0.6. Novas suítes cobrem retomada explícita, evidências atrasadas, limites do buffer e navegação lateral.

## 4.0.6 · código 49 · candidata (validação pendente)

- O HOME mantém uma única transação ativa, inclusive com toques repetidos. Uma nova tentativa exige evidência atual da Amazon, sem reiniciar a sequência por sinais secundários atrasados. A verificação passiva não reabre o launcher.
- Janelas ambíguas da Amazon são verificadas contra a atividade mais recente; uma janela confirmada não fica presa à supressão temporal de sinais atrasados. Preservados o primeiro acionamento imediato na API 28 e a recuperação do AlarmManager.
- O Guard só cancela a transição por navegação direcional quando o launcher já foi observado. A limpeza de RAM é elegível após a chegada confirmada, e não é invalidada por mera observação passiva. Uma avaliação bloqueada por verificação em andamento pode ser reagendada uma vez; varredura cancelada não impõe o intervalo de uma avaliação concluída.
- Mantidas as proteções dos três apps recentes, dos serviços ativos e dos processos críticos, com a ordem explícita no painel. Sem elevação de limites de limpeza ou novas permissões.
- Preservada a atividade do gerenciador durante operações de pacotes sob pressão de memória; corrigido o reconhecimento de nomes abreviados de serviços de acessibilidade.
- A revisão adicional evita que a mesma evidência atravesse dois caminhos de recuperação, espera uma confirmação curta apenas antes de repetir (não antes da primeira abertura), rejeita eventos de janela antigos e permite recuperar uma tentativa esgotada somente com evidência e limite de recuperação. Eventos sem classe exigem confirmação de HOME.
- A avaliação de RAM adiada pelo trabalhador anterior é liberada quando ele termina, sem consulta periódica. Uma nova avaliação ou mudança de navegação invalida a anterior.
- Testes de regressão incluem sinais acima de 350 ms, HOME consecutivo, janela confirmada dentro de 1,5 s, navegação após chegada, evidência repetida, mudança de relógio, trabalhador lento e reagendamento de RAM. A confirmação física do comportamento permanece necessária.

## 4.0.5 · código 48 · prévia

[Compilação 29](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.5-build.29) · [Testes e assinatura](https://github.com/FabioTrace/FireHomeBridge/actions/runs/52466762671) · [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/52467082015)

- O Guard evita reenviar uma abertura com o launcher já visível, agrupa sinais e interrompe tentativas pendentes ao detectar navegação. O Keeper passa a distinguir eventos já processados em aparelhos anteriores à API 28.
- Os três últimos apps distintos observados ficam fora da limpeza automática e manual, mesmo depois da janela de uso recente. O primeiro da lista mantém a proteção anterior. O sistema pode liberar memória por conta própria.
- O catálogo confere o pacote, a versão e a disponibilidade de abertura. Corrigidos o pacote do DumbTV e o endereço do FLauncher. O DumbTV usa o mesmo identificador do Guard antigo.
- A importação e o download usam o mesmo fluxo de validação. O APK pendente fica em cache privado e pode ser descartado. A desinstalação pede confirmação ao sistema com a permissão normal `REQUEST_DELETE_PACKAGES`. Cancelar preserva a seleção.

## 4.0.4 · código 47 · prévia

[Compilação 27](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.4-build.27) · [Testes e assinatura](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50965695837) · [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50965945237)

- A limpeza manual e a automática compartilham o controle de execução. Uma solicitação manual pode substituir uma avaliação na fila. A navegação invalida o trabalho antigo e impede que uma reabertura seja contabilizada como retorno automático após a mudança detectada.
- Em **Desempenho**, o painel mostra os motivos das decisões de memória. Até a API 28, uma nova análise compara o PSS dos apps elegíveis com a leitura anterior da sessão. O app não faz varreduras extras para essa comparação.
- Nas APIs 29 a 33, a seleção de apps ociosos considera atividades e serviços em primeiro plano observados. Uma pausa isolada não comprova que um app ficou ocioso.
- A tela inicial usa uma leitura de RAM por atualização. A medição do PSS do Bridge é executada em segundo plano enquanto o monitor está aberto.
- O diagnóstico do HOME separa descartes no leitor dos descartes no Guard e mostra o maior atraso de entrega observado na sessão do leitor. Os filtros e limites do HOME foram preservados.

## 4.0.3 · código 46 · prévia

[Compilação 25](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.3-build.25) · [Testes e assinatura](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961489180) · [Publicação verificada](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50961760340)

- O HOME mantém a verificação do launcher quando chega uma janela duplicada. Uma troca de aplicativo interrompe a verificação e sinais do leitor anteriores à troca são descartados.
- Em **Desempenho**, confira os descartes, os resultados das verificações e o tempo das consultas de uso durante a sessão do Guard.
- A limpeza automática aguarda o fim da transição. O app confere de novo a pressão de memória antes de enviar o lote. Até a API 28, confere também se os processos medidos mantêm PID, prioridade compatível e ausência de sincronização ativa.
- Após um lote automático com solicitações enviadas, uma segunda leitura mostra a variação da memória do aparelho se a navegação permanecer estável. O resultado fica na memória da sessão.
- A lista de processos volta a ser analisada ao retomar a tela. Em telas estreitas ou com fonte maior, as ações ficam abaixo dos dados do app.

## 4.0.2 · código 45 · prévia

[Compilação 21](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.2-build.21) · [Testes e assinatura](https://github.com/FabioTrace/FireHomeBridge/actions/runs/50950615075)

- A limpeza manual e a automática conferem o lote com uma consulta de processos. O resultado separa ausência, mesmo PID, novo PID, prioridade elevada e leitura inconclusiva. A variação de RAM é do aparelho inteiro.
- O HOME distingue o launcher principal, o de recuperação e uma abertura sem confirmação. Uma leitura sem destino não gera confirmação nem aciona a limpeza por chegada.
- O leitor descarta sinais de sessões encerradas. Os estados de leitura e as medições em andamento ficam na memória da sessão.
- No Android 9, o Guard acompanha mudanças do alarme enquanto está conectado. As notificações apenas atualizam o estado.
- Uma mudança de versão do sistema gera um aviso local para revisar permissões e testar HOME. A referência inicial é registrada ao abrir o gerenciador pela primeira vez nesta versão.

A validação no aparelho está pendente. A versão mantém os limites da limpeza e os intervalos das tentativas de HOME.

## 4.0.1 · código 44 · prévia

[Compilação 16](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.1-build.16) · Validação no aparelho pendente

- Organização das fontes Android, recursos, testes e ferramentas em pastas próprias.
- Versão centralizada em ProductIdentity. O Actions confere a árvore do commit e gera o índice de fontes junto com o artefato.
- Instalador para Windows com verificação do aparelho, do usuário e do arquivo. Permissões adicionais por opção explícita.
- APK, ZIP de instalação e respectivos SHA-256 separados no artefato de teste.
- O registro do alarme é mantido até a confirmação da restauração. A tela diferencia um Guard habilitado de um Guard conectado.
- Os botões de launcher ocupam mais de uma linha quando necessário. O foco usa cor e borda sem ampliar os botões.
- O leitor atualiza o status apenas quando ele muda, sem uma segunda transmissão interna.

## 4.0.0 · código 43

[Compilação 14](https://github.com/FabioTrace/FireHomeBridge/releases/tag/v4.0.0-build.14) · [Notas originais](docs/history/CHANGELOG-4.0.0.txt)

Migração para com.firehome.manager, catálogo de launchers e revisão da limpeza de memória.

As [notas arquivadas](docs/history) conservam os nomes e caminhos das versões originais.
