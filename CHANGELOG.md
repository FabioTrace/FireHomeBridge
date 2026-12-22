# Histórico de versões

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
