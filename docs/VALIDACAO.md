# Validação de uma versão candidata

Registre a versão, o código, o commit e o modelo testado. Não publique dados pessoais, endereços de rede ou logs brutos.

## Antes de instalar

- Confira o resultado dos testes, a assinatura, a impressão digital original e os hashes do APK e do instalador no Actions.
- Confirme que o aparelho usa Android e que o pacote, o certificado e o código permitem a atualização. Preserve dados e preferências.
- Em caso de migração do pacote antigo, pause o Guard antigo e verifique se a configuração de alarme foi restaurada. Se houver dúvida, pare e preserve o estado encontrado.

## No aparelho

1. Atualize a instalação existente. Verifique a seleção do launcher, os serviços de Acessibilidade e as permissões. Um serviço listado pode ainda estar desconectado.
2. Verifique a navegação por controle, o foco, os textos e os limites dos botões nas telas principais.
3. Teste HOME isolado e repetido a partir de outro app. Observe o que aparece na tela e confirme o launcher final. Compare o resultado da tela inicial do Bridge com o que apareceu na TV. Depois, abra outro app e confira se ele permanece em primeiro plano. Em **Desempenho**, compare os contadores do Guard antes e depois da sequência. Um registro de abertura não comprova o que foi exibido.
4. Verifique se a limpeza preserva reprodução, launcher, serviços essenciais e apps em uso. Compare memória disponível e tempo de reabertura em condições semelhantes. Confira o relatório da limpeza. Se ocorrer uma limpeza automática, aguarde cerca de 25 s sem mudar de app e compare a primeira e a segunda leitura em **Desempenho**. Registre se não houve lote. A ausência de PID na consulta não comprova encerramento nem ganho de memória.
5. Pause o mecanismo pelo app. Verifique a restauração do estado original do alarme quando aplicável. Só então reative e confira o comportamento após reiniciar o aparelho.

## Se houver falha

Evite limpar dados, desinstalar ou forçar parada durante uma restauração pendente. Preserve o registro local e verifique as permissões. Uma correção distribuída deve usar a chave original e um código de versão superior. A versão anterior pode não aceitar instalação por cima da nova.
