# Arquitetura

O projeto usa Java e recursos Android nativos. O manifesto declara o pacote `com.firehome.manager`, o provedor privado de APK e a permissão interna limitada à mesma assinatura. Os arquivos Java ficam em [com/firehome/manager](../app/src/main/java/com/firehome/manager).

## Componentes

- **ManagerActivity** apresenta a interface para controle remoto, o diagnóstico e as configurações.
- **Guard** é o serviço de Acessibilidade. Coordena os eventos do HOME e o ciclo de vida do HomeLogcatWatcher. A disponibilidade dos sinais depende das permissões, da conexão do serviço e do sistema.
- **HomeLogParser, ReaderSession, HomeRequestGate, HomeLaunchPolicy e HomeEvidence** separam interpretação de eventos, validação de sessão, deduplicação, tentativas de abertura e confirmação do destino. Os testes dessas regras rodam sem o Android.
- **AlarmConfig, AlarmRecovery e AlarmTuning** controlam o ajuste opcional de alarme na API 28. Ele afeta uma configuração global e requer permissão especial. O registro local guarda os valores anterior e aplicado. Na restauração, o app confere o valor atual e preserva o registro em caso de conflito ou falha de leitura.
- **Keeper e BootReceiver** atendem ao caminho legado abaixo da API 28. Nas APIs seguintes, o sistema é responsável por conectar o serviço de Acessibilidade.
- **LauncherCatalog, LauncherController e ApkProvider** atendem à seleção de launcher e ao envio de um APK escolhido para o instalador do Android.
- **RamGuardian, RamCleanupPolicy e RamVerification** coordenam o diagnóstico e a seleção de processos em segundo plano, com proteções para apps em uso e serviços essenciais. Restrições do sistema podem limitar a limpeza.

## Privacidade

A referência da versão do sistema e o aviso de atualização ficam no aparelho. O acesso aos logs permite ler eventos de sistema. A Acessibilidade é usada para sinais de navegação. A configuração do serviço desativa a leitura do conteúdo das janelas. O app usa a rede para funções de catálogo e download. Conceda apenas os acessos necessários e evite publicar históricos de uso e logs brutos.
