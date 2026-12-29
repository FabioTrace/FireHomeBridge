# Arquitetura

O projeto usa Java e recursos Android nativos. O manifesto declara o pacote `com.firehome.manager`, o provedor privado de APK e a permissão interna limitada à mesma assinatura. Os arquivos Java ficam em [com/firehome/manager](../app/src/main/java/com/firehome/manager).

## Componentes

- **ManagerActivity** apresenta a interface para controle remoto, o diagnóstico e as configurações.
- **Guard** é o serviço de Acessibilidade. Coordena os eventos do HOME e o ciclo de vida do HomeLogcatWatcher. A disponibilidade dos sinais depende das permissões, da conexão do serviço e do sistema.
- **HomeLogParser, ReaderSession, HomeRequestGate, HomeTransaction, HomeLaunchPolicy e HomeEvidence** separam interpretação de eventos, validação de sessão, deduplicação, tentativas de abertura e confirmação do destino. Os testes dessas regras rodam sem o Android.
- **AlarmConfig, AlarmRecovery e AlarmTuning** controlam o ajuste opcional de alarme na API 28. Ele afeta uma configuração global e requer permissão especial. O registro local guarda os valores anterior e aplicado. Na restauração, o app confere o valor atual e preserva o registro em caso de conflito ou falha de leitura.
- **Keeper e BootReceiver** atendem ao caminho legado abaixo da API 28. Nas APIs seguintes, o sistema é responsável por conectar o serviço de Acessibilidade.
- **LauncherCatalog, LauncherController e ApkProvider** atendem à seleção de launcher e ao envio de um APK escolhido para o instalador do Android.
- **RamGuardian, RamCleanupPolicy, RamWorkGate e RamVerification** coordenam o diagnóstico e a seleção de processos em segundo plano, com proteções para apps em uso e serviços essenciais. Restrições do sistema podem limitar a limpeza.

## Do HOME à avaliação de memória

O Guard só substitui o trabalho anterior depois que o filtro aceita um sinal. Os intervalos de 75 ms para repetição e 1.500 ms para a janela que segue um sinal antecipado continuam independentes. A solicitação tem até seis tentativas e expira em 9 s. A ativação da tela pode retomar uma tentativa vencida dentro do mesmo limite. As novas tentativas na API 28 dependem do ajuste de alarme.

A chegada do launcher inicia duas verificações, após 450 ms e mais 1.100 ms. Com o destino já à frente, o Guard consome a tecla HOME sem enviar outra abertura. Um sinal antecipado indireto pode iniciar uma verificação passiva se não houver outra em curso. Uma janela real da Amazon continua sujeita aos filtros. Uma tecla de navegação observada cancela o trabalho pendente e segue para o app. Antes de repetir a abertura, o Guard consulta o primeiro plano desde o pedido, quando há acesso ao uso. No caminho legado, o Keeper trata cada entrada em primeiro plano uma vez. A recuperação exige uma nova observação do HOME do sistema nos eventos de uso. O filtro permite até três recuperações em 10 s. Uma consulta sem resultado permanece inconclusiva. Os tempos de entrega usam o relógio monotônico. A consulta de uso usa o relógio civil a partir da chegada observada. Os contadores e tempos de consulta são locais à sessão do Guard.

RecentApps guarda até três pacotes elegíveis distintos, em ordem de uso. O último mantém o campo das versões anteriores e é excluído já na triagem. Os três são revalidados antes de cada solicitação de encerramento. Uma nova transição invalida tarefas de limpeza pendentes. A limpeza após o HOME exige chegada observada e conclusão da verificação. O modo automático confere a pressão antes de selecionar candidatos e antes do lote. Até a API 28, uma leitura por candidato reúne PID, prioridade e atividade de sincronização no momento da revalidação automática. A limpeza manual também compara o conjunto de PIDs antes e depois da medição de memória.

O lote automático mantém a verificação após 4 s. Se houve envio, o app agenda uma única leitura adicional para cerca de 25 s após o lote. Uma nova navegação detectada invalida a comparação. Essa leitura não encerra apps e não amplia o tempo de proteção por retorno de processos. A partir da API 29, a leitura adicional mostra somente a RAM do sistema. Na API 34 ou superior, o monitoramento permanece passivo.

## Coordenação de memória e diagnóstico na 4.0.4

O controle de execução permite apenas um lote por vez. Uma limpeza manual confirmada pode substituir uma avaliação automática que ainda está na fila. Após um envio, o controle reserva quatro segundos para a primeira medição. O intervalo por pacote de 15 minutos da limpeza automática também vale para pacotes que receberam solicitação manual. Uma troca de app detectada invalida o lote sem liberar uma operação ainda em curso. O sistema decide se atende cada solicitação.

Nas APIs 29 a 33, RamUsage considera os eventos de seis horas de Uso de Apps. Exige parada de atividade, ausência de atividade ou serviço em primeiro plano ainda aberto nos eventos e o intervalo de preservação configurado. A pausa sozinha é insuficiente. A visibilidade dos eventos depende do sistema. Os serviços e atividades que não aparecem no histórico não podem ser identificados por esse mecanismo.

RamDecisions registra os motivos das avaliações em memória. RamScanHistory mantém até 48 medições da última análise de candidatos da tela, sem histórico em disco. Duas leituras do mesmo pacote não comprovam que o mesmo processo permaneceu ativo no intervalo. A medição do PSS do Bridge usa o executor existente, com intervalo mínimo de seis segundos durante o monitoramento. As estatísticas do leitor reiniciam ao abrir uma sessão. O atraso de entrega vai da leitura à recepção no Guard e não mede o tempo do toque até a imagem.

## Privacidade

A referência da versão do sistema e o aviso de atualização ficam no aparelho. O acesso aos logs permite ler eventos de sistema. A Acessibilidade é usada para sinais de navegação. A configuração do serviço desativa a leitura do conteúdo das janelas. O app usa a rede para funções de catálogo e download. Conceda apenas os acessos necessários e evite publicar históricos de uso e logs brutos.


## Instalação e remoção de launchers

InstallerPolicy verifica integridade, identidade de pacote, API mínima e versão. InstallerCache mantém uma única referência local ao APK validado. O instalador recebe acesso de leitura ao arquivo indicado. A instalação e a remoção passam pela interface do sistema. O retorno ao catálogo consulta o PackageManager e preserva a preferência se o pacote estiver indisponível. Nesse caso o destino efetivo passa à recuperação disponível ou à tela de fábrica. A lista de Acessibilidade não revela se o launcher também substitui HOME internamente.
