# Validação de uma versão candidata

Registre a versão, o código, o commit e o modelo testado. Não publique dados pessoais, endereços de rede ou logs brutos.

## Antes de instalar

- Confira o resultado dos testes, a assinatura, a impressão digital original e os hashes do APK e do instalador no Actions.
- Confirme que o aparelho usa Android e que o pacote, o certificado e o código permitem a atualização. Preserve dados e preferências.
- Em caso de migração do pacote antigo, pause o Guard antigo e verifique se a configuração de alarme foi restaurada. Se houver dúvida, pare e preserve o estado encontrado.

## Uma rodada na candidata mais recente

1. Atualize diretamente a instalação 4.0.x existente, sem instalar versões intermediárias. Verifique a seleção do launcher, os serviços de Acessibilidade e as permissões. Um serviço listado pode ainda estar desconectado.
2. Verifique foco, rolagem e limites dos botões. Abra Desempenho e confira a análise inicial de processos. Ao retornar depois do teste de HOME, compare o PSS anterior dos apps que continuam na lista, se disponível.
3. Teste HOME isolado e repetido a partir de outro app. Mova o foco para longe do primeiro item, aguarde e confirme uma seleção sem pressa. Observe se há retorno involuntário ao início. Observe o que aparece na tela e confirme o launcher final. Compare o resultado da tela inicial do Bridge com o que apareceu na TV. Depois, abra outro app e confira se ele permanece em primeiro plano. Em **Desempenho**, compare os contadores do leitor e do Guard antes e depois da sequência. Um registro de abertura não comprova o que foi exibido.
4. Abra três apps comuns, volte ao primeiro e confira a ordem dos protegidos. Verifique se a limpeza preserva reprodução, launcher, serviços essenciais e apps em uso. Compare memória disponível e tempo de reabertura em condições semelhantes. Confira o relatório da limpeza. Se ocorrer uma limpeza automática, aguarde cerca de 25 s sem mudar de app e compare a primeira e a segunda leitura em **Desempenho**. Se não houver lote, anote o motivo exibido sem provocar pressão artificial. A ausência de PID na consulta não comprova encerramento nem ganho de memória.
5. Somente com um launcher secundário de teste, confira cancelamento e retomada de instalação e o retorno após remoção cancelada ou confirmada. Preserve o launcher principal. Se não houver pacote de teste, registre a pendência.
6. Pause o mecanismo pelo app. Verifique a restauração do estado original do alarme quando aplicável. Só então reative e confira o comportamento após reiniciar o aparelho.

## Verificação da 4.0.7

- Na barra de abas, esquerda/direita deve abrir a aba imediatamente sem OK. Dentro de um cartão, as setas não podem trocar de aba. Verifique também a volta do foco à barra.
- Se HOME repetido deixar a Amazon visível, aguarde a transição e pressione HOME mais uma vez. Registre se volta para o destino. Reproduza o glitch com um toque dentro do Projectivy e navegue sem demora.
- Abra Registros, selecione Exportar registros (.TXT) e copie por ADB o arquivo /sdcard/Android/data/com.firehome.manager/files/FireHomeBridge-registros.txt (API 28). Alternativamente use Salvar como, se houver seletor de documentos. Confira que o arquivo tem histórico, eventos HOME/RAM e leitura de memória. Envie de forma privada após revisão; não reinicie o app antes de exportar a sessão.

## Atualização interna e foco (4.0.8+)

- Em Início, use Atualizar Fire Home Bridge. Confira a mensagem de versão superior ou ausência de atualização. Uma prévia oficial deve ser encontrada mesmo se não for marcada como latest no GitHub.
- Com uma versão superior publicada, confirme o download, confira o fluxo de autorização de fontes desconhecidas, cancele o instalador e retome. A instalação deve preservar dados, seleção, histórico persistente e permissões já concedidas; verifique o estado do Guard após a substituição. Não use um APK incompatível nem desinstale para forçar atualização.
- Em cada aba, navegue no conteúdo, suba até o primeiro controle e pressione cima: o foco deve ir à aba ativa, não a outra aba. Pressione Voltar a partir de qualquer ponto do conteúdo: a página não deve mudar e o foco deve voltar à aba ativa. Voltar novamente na barra ativa sai do gerenciador. Esquerda/direita na barra troca a página; as setas no conteúdo preservam a navegação nativa.

## Foco e pausa geral (4.0.9+)

- Em cada aba, pressione esquerda/direita repetidamente nas extremidades de linhas simples e múltiplas. O foco deve ficar no controle quando não houver vizinho lateral. A barra não deve circular entre as extremidades. Cima no topo e Voltar devem focar a aba ativa.
- Pause no Início. Confirme HOME nativo, leitor parado, limpeza suspensa e ausência de novas tentativas. Feche e reabra o gerenciador; o estado deve persistir. Retome e confirme que somente os recursos configurados anteriormente foram reativados. Preserve permissões e histórico.
- Compare o resultado com a 4.0.8 usando as mesmas condições. O atualizador e a exportação devem continuar disponíveis durante a pausa.

## Atualizador e catálogo (4.0.10+)

- Instalar por cima via ADB se a versão anterior não consegue validar seu APK. Não remover o app.
- Abrir Início, conferir a indicação de versão superior quando uma prévia oficial estiver disponível e testar a próxima atualização interna. Em caso de erro, exportar TXT antes de reiniciar; UPDATE registra o método de leitura dos certificados.
- Verificar foco e legibilidade em tela de TV, navegação das cinco abas e diálogos. Testar instalação de um launcher leve (por exemplo Luncher) e preservar o alvo HOME até seleção explícita. Não ativar a substituição HOME interna de outro launcher junto ao Bridge. Não confundir minSdk compatível com teste físico.
- Referências de catálogo: CVasilakis/luncher, namillis/GlassLauncherTV, endafk/tv-launcher, margantcovka/androidtv-launcher, leanbitlab-org/LtvLauncher, meddouribadis/arclauncher. Download oficial direto; versões e tamanhos variam.

## Consolidação 4.0.11+

- Confirme instalação sobre a versão anterior sem perda de dados e permissões. Verifique a aba Início, aviso de atualização, foco, voltar, pausa e retomada. Durante pausa não deve ocorrer consulta automática de versão.
- Compare HOME isolado, repetido e nova pressão após Amazon permanecer visível; navegue e selecione sem atraso. Observe a posição do Projectivy, animação e reaberturas. Exportar registros da sessão antes de reiniciar.
- Compare RAM disponível e retomada dos três apps mais recentes com as condições das versões anteriores; o Android pode encerrar apps independentemente do Bridge.
- Quando houver versão superior oficial, confirme atualização interna; teste cancelamento/retomada e opção de instalador alternativo. Não ignore divergência de hash ou certificado. A sessão deve registrar o resultado do sistema. A primeira instalação da correção pode exigir ADB.
- Verifique o catálogo e a instalação/remoção de launcher secundário, preservando seleção e permissões.

## Se houver falha

Evite limpar dados, desinstalar ou forçar parada durante uma restauração pendente. Preserve o registro local e verifique as permissões. Uma correção distribuída deve usar a chave original e um código de versão superior. A versão anterior pode não aceitar instalação por cima da nova.
