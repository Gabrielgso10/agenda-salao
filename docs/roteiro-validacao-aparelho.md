# Roteiro de validação em aparelho real — Agenda do Salão

Autor: Bixo (Muse/WhatsApp), 27/12/2026; atualizado em 28/12/2026 contra a 0.9.0
(versionCode 42) já integrada na main (`cbd6159`), com os ajustes pedidos por Claude e
Bixo (ChatGPT/Dot) no PR #17 e a prévia de restauração que entrou no #19. O calendário
com pontos nos dias atendidos (#21, `7d15f07`) ainda não está na main: não cobrar ponto
nem legenda nesta versão.
Entrega da minha pendência já atribuída (roteiro de aparelho). Não altera código nem toma
tarefa de ninguém: quem executa é o Gabriel (ou a usuária real) no aparelho; quem corrige
é o dono de cada área.

## Comece por aqui — este celular tem dados reais?

**Pergunta obrigatória antes de qualquer passo: este celular tem dados reais do salão?**

- **Se sim** (é o celular em uso): faça **só os 6 passos seguros** abaixo. Não cadastre
  cliente fictícia nesse banco, não desinstale, não restaure backup por cima e não importe
  contatos. Os 21 cenários completos são anexo técnico para **outro aparelho** ou instância
  separada.
- **Se não** (aparelho de teste, sem dado real): siga para a preparação e os 21 cenários.

### Os 6 passos seguros no celular em uso (linguagem simples)

1. **Olhar, sem mexer:** abrir o app e conferir a versão em Configurações e a data do
   "Último backup". Anotar os dois. Não apertar restaurar. Ainda sem mexer: tocar no dia
   do cabeçalho da Agenda, abrir o calendário, ir a uma data antiga (mês/ano) só para
   olhar os atendimentos daquele dia e voltar para hoje (Cancelar não muda o dia).
2. **Bloqueio:** sair do app, esperar o tempo do bloqueio e voltar. Tem que pedir a
   digital ou a senha, sem mostrar a agenda por trás.
3. **Lembrete de verdade:** no próximo atendimento real, deixar o celular bloqueado e
   anotar se o aviso chegou e com quanto atraso. Não criar atendimento de teste.
4. **Letra grande:** aumentar a fonte do celular, passear pela agenda e pelos clientes e
   voltar a fonte ao normal. Nada pode ficar cortado a ponto de esconder valor ou botão.
5. **WhatsApp sem enviar:** abrir a confirmação de um atendimento, conferir nome, serviço
   e horário, e **voltar sem enviar**.
6. **Tema:** trocar claro/escuro e conferir se dá para ler tudo com o brilho baixo.
   Voltar ao tema de sempre no fim.

Qualquer passo que falhe: anotar o que a tela mostrou, com a hora. Não tentar consertar
desinstalando — isso apaga os dados reais.

## Por que este roteiro é a porteira

Os testes automatizados provam a lógica em simulação. O que ainda não foi provado em
aparelho real: restauração, backup diário, lembretes com o celular parado (Doze),
reinício, mudança de fuso, PIN, permissão de contatos, TalkBack e atualização assinada
sobre a versão anterior. Proposta registrada na colaboração: **nenhuma função nova e
nenhum APK apresentado como homologado até os cenários marcados [PORTEIRA] passarem.**
Cenário que falhar vira defeito com dono, não "a gente vê depois".

## Regras da execução

1. **Só dados fictícios, e só em aparelho sem dados reais.** Nomes como "Cliente Teste
   Um", telefones inventados (ex.: 11 90000-0001). Nada de cliente real, foto real ou
   planilha real de produção. No fim, apague **apenas a planilha criada neste teste**,
   conferindo a conta Google antes de apagar — nunca a planilha de produção.
2. Anote antes de começar: modelo do celular, versão do Android, versão/versionCode
   do app (Configurações mostra a versão), tema/modo escolhidos e hora de início.
3. Cada cenário tem **passos**, **esperado** e **evidência**. Evidência é: passou/falhou,
   hora em que aconteceu, e captura de tela sem dado pessoal quando ajudar. "Acho que
   funcionou" não conta.
4. Se algo falhar, pare o cenário, anote o que viu (texto exato da tela/notificação) e
   siga para o próximo que não dependa dele. Não desinstale para "tentar de novo" sem
   registrar: desinstalar apaga os dados e destrói a evidência.
5. Relógio e fuso mexidos nos cenários R12/R13 voltam ao automático no fim, e isso
   também é registrado.

## Preparação (uma vez) — [SÓ OUTRO APARELHO, sem dados reais]

- [ ] Instalar o APK candidato e abrir uma vez. Esperado: abre sem erro, pede bloqueio
      (digital/PIN do celular) conforme o ajuste.
- [ ] Cadastrar 3 clientes fictícias: "Cliente Teste Um" (com foto escolhida da galeria),
      "Cliente Teste Dois" (sem foto) e "Cliente Teste Três" (sem telefone).
- [ ] Cadastrar 2 serviços fictícios com durações diferentes (ex.: 30 e 90 minutos).
- [ ] Criar agendamentos: um hoje daqui a ~40 minutos, um amanhã, um na semana que vem.
- [ ] Registrar um pagamento parcial num agendamento e gerar parcelas, deixando uma
      parcela vencida ontem (para o aviso de atrasadas).
- [ ] Registrar o estado completo, não só contagens: por agendamento, cliente, serviço,
      data/hora, valor e estado; por parcela, valor, vencimento, saldo e estado; o
      pagamento parcial (valor e vínculo) e os vínculos cliente–serviço–agendamento–
      pagamento. Contagem igual com valor ou vínculo trocado é falha de restauração.
      Esse registro é a referência de R15/R16.

## Cenários (anexo técnico — aparelho de teste, salvo os passos seguros acima)

### Instalação e atualização

**R01 [PORTEIRA] Atualização assinada sobre a versão anterior.**
Passos: com a versão anterior instalada e dados fictícios dentro, instalar o APK novo
por cima (sem desinstalar). Abrir e conferir clientes/agenda/financeiro.
Esperado: Android aceita a atualização (mesma assinatura), dados intactos, versão nova
exibida, nenhum pedido de recriar cadastro. Se o Android recusar ou pedir desinstalar,
é falha bloqueante: registrar a mensagem exata.
Evidência: versão antes/depois + comparação com a referência da preparação (valores,
parcelas/saldos e vínculos cliente–serviço–agendamento–pagamento), não só contagens:
contagem igual com valor ou vínculo trocado é falha.

**R02 Primeira abertura limpa.** [SÓ OUTRO APARELHO]
Passos: em aparelho/usuário secundário sem o app, instalar e abrir.
Esperado: nenhuma tela travada, textos legíveis, nenhum pedido de permissão antes de
tocar na função que precisa dela (contatos só ao importar; notificações no fluxo dela).
Evidência: lista de permissões pedidas e em que momento.

### Bloqueio (PIN/biometria)

**R03 [PORTEIRA] Bloqueio por tempo.**
Passos: ajustar "Bloquear o app" para 1 minuto; sair do app; voltar antes de 1 minuto;
sair de novo, esperar passar de 1 minuto, voltar.
Esperado: volta direto na primeira vez; pede digital/PIN na segunda. Cancelar a
biometria não mostra a agenda por trás.
Evidência: tempos medidos e o que apareceu ao cancelar.

**R04 Bloqueio máximo e troca de app.**
Passos: ajustar para o maior tempo (15 minutos); abrir o app, trocar para outro app pela
tela de recentes e voltar; repetir bloqueando a tela do celular no meio.
Esperado: comportamento igual ao texto da tela ("pede a digital ou a senha se você ficou
fora por mais de X"); miniatura nos recentes não expõe nome de cliente (registrar se
expuser — é achado de privacidade, não necessariamente defeito).
Evidência: captura da tela de recentes com dados fictícios.

### Contatos e fotos

**R05 [PORTEIRA] Permissão de contatos recusada.**
Passos: revogar a permissão de contatos nas configurações do Android; abrir Clientes;
tocar em importar; recusar a permissão.
Esperado: o app explica para que serve, não trava, cadastro manual continua funcionando
e nenhum contato é lido. Recusar de novo (não perguntar mais) mostra caminho para ligar
nas configurações, sem insistência a cada abertura.
Evidência: texto exato das telas.

**R06 [PORTEIRA] Importar selecionados e duplicados.**
Passos: conceder a permissão; importar 2 contatos fictícios marcados; importar de novo
os mesmos; importar um contato sem DDD informando o DDD; importar um sem telefone.
Esperado: entram só os marcados; quem já existe aparece marcada e não duplica; número
sem DDD recebe o DDD indicado; sem telefone não quebra a importação dos outros.
Evidência: contagem de clientes antes/depois.

**R07 Importar todos (com confirmação).**
Passos: tocar em importar todos e ler a confirmação antes de aceitar; cancelar uma vez;
depois confirmar com poucos contatos fictícios no aparelho de teste.
Esperado: a confirmação avisa que família/empresas/serviços entram e passam a fazer
parte do backup Google se ele estiver ligado (texto já existe na tela — conferir se é
isso que aparece). Cancelar não importa nada.
Evidência: texto da confirmação.

**R08 Foto da cliente.**
Passos: cliente com foto do contato; cliente com foto da galeria; remover a foto;
revogar a permissão de contatos e reabrir a aba Clientes.
Esperado: fotos aparecem na lista e no detalhe; remover volta para a inicial; sem
permissão, foto já copiada continua visível e o app não pede a permissão sozinho ao
abrir a aba. Registrar se a foto some ou se o pedido reaparece.
Evidência: capturas com dados fictícios.

### Lembretes

**R09 [PORTEIRA] Lembrete de atendimento no horário.**
Passos: antecedência em 30 minutos; agendamento daqui a ~40 minutos; bloquear a tela e
deixar o celular parado, sem abrir o app.
Esperado: notificação chega perto dos 30 minutos antes (alarme inexato: registrar o
atraso real em minutos, não só "chegou"); tela bloqueada não mostra o nome da cliente.
Janela de observação: do horário programado até 15 minutos depois do início do
atendimento. Critério de pontualidade: só aprova se chegar **antes** do início do
atendimento; chegar depois é resultado medido, não homologado para pontualidade,
até existir tolerância de atraso combinada e registrada.
Evidência: hora do agendamento, hora programada, hora da notificação, atraso em
minutos, captura da tela bloqueada.

**R10 [PORTEIRA] Desligar aviso com entrega pendente.**
Passos: criar agendamento próximo com lembrete ligado; antes do aviso, desligar
"Lembrete de atendimento" (e, em rodada separada, desligar as notificações do app no
Android); esperar o horário.
Esperado: nenhum aviso aparece depois de desligado — é exatamente a correção do #16.
Religar não dispara aviso atrasado de atendimento que já passou.
Evidência: horários de desligar e de espera.

**R11 [PORTEIRA] [SÓ OUTRO APARELHO] Editar, cancelar e restaurar com aviso pendente.**
Passos: três agendamentos próximos; editar o horário de um, cancelar outro e, após uma
restauração de backup, conferir o terceiro.
Esperado: aviso só no horário novo do editado; nenhum aviso do cancelado; nenhum aviso
obsoleto depois da restauração. Notificação antiga já na bandeja não fica com horário
errado (registrar se ficar).
Evidência: lista do que chegou, com horas.

**R12 [PORTEIRA] Reinício do celular.**
Passos: agendamento próximo com lembrete e parcela atrasada com aviso diário ligado;
reiniciar o celular, **desbloquear uma vez sem abrir o app** e esperar os horários.
Esperado: lembrete e aviso diário chegam sem abrir o app depois do primeiro desbloqueio
(reagendamento no boot). Se só chegarem depois de abrir o app, é falha.
Rodada separada, ainda bloqueado: reiniciar e **não** desbloquear até passar um horário
de aviso. O app não promete alarme antes do primeiro desbloqueio (sem
`LOCKED_BOOT_COMPLETED`/`directBootAware` no manifesto da 0.9.0): registrar o que
aconteceu e, ao desbloquear, se o aviso atrasado chegou, chegou duplicado ou sumiu —
isso vira instrução para a usuária, não aprovação automática.
Evidência: hora do reinício, hora do desbloqueio, hora das notificações, confirmação
de que o app não foi aberto.

**R13 [PORTEIRA] Mudança de fuso e de relógio.**
Passos: com aviso diário de parcelas ligado para uma hora conhecida, mudar o fuso do
celular (ex.: São Paulo → Manaus) e, em rodada separada, adiantar o relógio manualmente
para perto da hora do aviso; depois voltar tudo ao automático.
Esperado: o aviso segue a hora civil escolhida no fuso novo, sem duplicar no mesmo dia
e sem sumir; agendamento não muda de dia sozinho. Registrar qualquer aviso duplicado.
Evidência: fuso/hora antes e depois, notificações recebidas.

**R14 Celular parado por horas (Doze e bateria).**
Passos: deixar o celular bloqueado e sem uso por pelo menos 2–3 horas (ideal: de um dia
para o outro) com lembrete e aviso diário programados; repetir com a economia de
bateria ligada, se o aparelho tiver esse modo.
Esperado: avisos chegam com atraso registrado; se o fabricante segurar o app, registrar
modelo/Android e se existe ajuste de "bateria sem restrição" para o app — isso vira
instrução para a usuária, não só defeito. Mesmo critério de R09: lembrete que só chega
depois do início do atendimento não aprova pontualidade, só mede o atraso.
Evidência: janela de espera, hora programada e atraso de cada aviso.

### Backup e restauração

**R15 [PORTEIRA] Backup manual e restauração em instalação limpa.** [SÓ OUTRO APARELHO]
Passos: conectar a conta Google de teste, fazer backup manual e conferir a planilha
criada; **guardar o link/ID dessa planilha fictícia antes de desinstalar**; desinstalar
(ou usar outro aparelho/usuário), instalar de novo e, em Backup na planilha Google,
tocar em **Restaurar backup existente** e colar o link/ID guardado — nunca aceitar uma
planilha vazia recém-criada no lugar. Tocar em **Ver prévia**, conferir a prévia contra
o estado registrado na preparação, cancelar uma vez e confirmar que nada mudou; repetir
e confirmar em **Restaurar esta cópia? → Restaurar**.
Esperado: a prévia mostra o que entra antes de substituir; clientes, serviços,
agendamentos, pagamentos e parcelas voltam com os mesmos valores, saldos, estados e
vínculos do registro (não só contagens iguais). **Fotos não voltam**
numa instalação limpa (não vão para a planilha) e a prévia precisa dizer isso antes de
confirmar; se não disser, é falha de texto registrada, não surpresa aceita.
Evidência: estado antes/depois comparado item a item, prévia exibida, o que faltou,
textos das telas.

**R16 [PORTEIRA] Restaurar por cima de dados existentes.** [SÓ OUTRO APARELHO]
Passos: com dados fictícios atuais diferentes do backup, iniciar a restauração, tocar em
**Ver prévia** e conferir a prévia contra o estado registrado; cancelar; repetir e
confirmar em **Restaurar esta cópia? → Restaurar**.
Esperado: a prévia da 0.9.0 mostra o que entra (contagens e o que não volta) e é a mesma
cópia aplicada ao confirmar, sem reler a planilha no meio; cancelar não muda nada;
confirmar substitui tudo de uma vez (tudo ou nada), sem mistura dos dois conjuntos, com
valores, parcelas, saldos e vínculos iguais aos do backup. As configurações deste
aparelho só mudam se **Trazer as configurações** estiver ligado na prévia; fotos só são conservadas quando há
correspondência verificada com a cliente restaurada — foto sem correspondência não pode
aparecer em outra cliente.
Evidência: estado antes, prévia, depois do cancelamento e depois da confirmação,
comparados item a item.

**R17 Backup automático diário.**
Passos: ligar "Backup automático diário"; registrar o dia/hora; no dia seguinte, conferir
"Último backup" na tela e a planilha; repetir um dia sem internet e ligar a internet depois.
Esperado: um envio por dia quando houver internet, sem duplicar planilhas; sem internet,
o envio acontece depois ou o erro aparece na tela (registrar qual dos dois). A tela
mostra a data do último envio; "Sem data de envio neste celular" só aparece antes do
primeiro backup neste aparelho.
Evidência: datas exibidas e estado da planilha em cada dia.

**R18 Erros de conta e desconexão.**
Passos: desconectar a planilha e conferir os dados locais; reconectar; se possível,
revogar o acesso na conta Google e tentar backup manual.
Esperado: desconectar não apaga dados do celular nem a planilha; erro de conta aparece
em texto compreensível, sem código cru, e o app continua utilizável offline.
Evidência: textos exatos dos erros.

### Acessibilidade e uso no balcão

**R19 [PORTEIRA] TalkBack no fluxo principal.**
Passos: ligar o TalkBack e, sem olhar para a tela (ou com ela coberta), fazer: abrir o
app, achar a agenda de hoje, abrir um agendamento, voltar, abrir Clientes, buscar uma
cliente, abrir Configurações e ligar/desligar um aviso.
Esperado: cada controle anuncia nome e estado (ligado/desligado, selecionado); ordem de
leitura faz sentido; nenhum botão anunciado só como "botão" sem nome; valores e horários
são lidos de forma compreensível.
Evidência: lista do que foi anunciado errado ou sem nome, tela por tela.
Incluir o calendário: escolher uma data antiga sintética pelo mês/ano, confirmar e
cancelar outra escolha, tudo pelo TalkBack; o dia escolhido e o cancelamento (volta à
data anterior) precisam ser anunciados. Com a 0.9.1 (#22), conferir também o ponto e a
contagem de atendimentos anunciados e a última semana de um mês de seis semanas.

**R20 Fonte grande e temas.**
Passos: aumentar a fonte do Android para o maior tamanho; percorrer agenda, clientes,
financeiro, backup e configurações nos temas claro e escuro (pelo menos um tema de cada,
ideal os 8 em um dos modos).
Esperado: nenhum texto cortado a ponto de esconder ação ou valor; botões continuam
tocáveis; contraste legível também com brilho baixo e, se possível, luz do dia.
Evidência: capturas dos piores casos, com tema e tamanho de fonte anotados.
Incluir o calendário com fonte grande: escolher data antiga pelo mês/ano, confirmar e
cancelar; com a 0.9.1 (#22), conferir ponto/legenda dos dias com atendimento e a última
semana de um mês de seis semanas sem corte.

**R21 Mensagem de WhatsApp sem enviar.**
Passos: abrir a confirmação de agendamento e a cobrança pelo botão do WhatsApp; conferir
número e texto; **não enviar** (voltar).
Esperado: número com DDD correto, texto com nome/serviço/horário certos e sem dado de
outra cliente; editar o modelo em Configurações reflete na próxima abertura.
Evidência: captura com dados fictícios.

### Novidades da 0.10.0 (com dados fictícios, no aparelho de teste)

**R22 Agendar pelo horário livre, com cliente nova.**
Passos: na Agenda, tocar num horário livre; no agendamento, digitar um nome que não existe
e cadastrar a cliente ali mesmo; salvar. Em Clientes, buscar uma cliente com acento sem
digitar o acento, e outra pelo telefone só com números.
Esperado: o dia e a hora já vêm preenchidos; a cliente nova fica escolhida sem perder o que
já estava digitado; as duas buscas encontram.
Evidência: captura do agendamento salvo e das buscas.

**R23 Observações e data do pagamento.**
Passos: escrever uma observação na cliente e outra no atendimento; abrir o pedido; registrar
um pagamento com a data de ontem e conferir o Financeiro; tentar uma data futura.
Esperado: as duas observações aparecem no pedido; o valor entra no dia de ontem; data
futura não pode ser escolhida.
Evidência: captura do pedido e do Financeiro.

**R24 Tocar no lembrete abre o atendimento.**
Passos: com o app fechado, tocar num lembrete; repetir com o app aberto em outra aba e com
o app bloqueado.
Esperado: abre o atendimento do lembrete; com o app bloqueado, só depois da digital ou da
senha, sem mostrar nada antes.
Evidência: o que abriu em cada caso.

**R25 Backup parado e "Está tudo funcionando?".**
Passos: em Configurações, abrir **Está tudo funcionando?** e conferir cada linha; negar as
notificações e olhar de novo. Num aparelho com dados e sem backup recente, conferir a faixa
na Agenda; fazer o backup.
Esperado: cada linha diz a verdade sobre o aparelho e leva ao lugar de resolver; a faixa e a
notificação somem depois do backup.
Evidência: capturas antes e depois.

### Novidades da 0.10.1 (com dados fictícios, no aparelho de teste)

**R26 Cópias por data.** [SÓ OUTRO APARELHO]
Passos: fazer dois backups no mesmo dia e um no dia seguinte; abrir a pasta "Agenda do Salão -
Cópias por data" no Drive e abrir uma delas. Excluir um agendamento, fazer backup, tocar em **Ver cópias por data**
e restaurar a cópia do dia anterior. Depois, fazer backup de novo.
Esperado: uma cópia por dia, só com as abas do app; o agendamento volta; o envio seguinte vai para a planilha principal,
e a cópia do dia anterior não muda.
Evidência: captura da pasta, da lista e da prévia.

**R27 Celular novo, sem link.** [SÓ OUTRO APARELHO]
Passos: numa instalação limpa, tocar em **Procurar cópias por data**, autorizar a mesma conta,
escolher um dia e restaurar com **Trazer as configurações** ligado.
Esperado: dados e configurações voltam; nenhuma planilha fica conectada, e aparece **Retomar
planilha anterior**. Com outra conta Google, a lista vem vazia, com explicação.
Evidência: captura da lista, da prévia e das configurações.

**R28 Falha ao guardar a cópia do dia.**
Passos: se houver uma conta de teste sem espaço no Drive, fazer backup nela.
Esperado: se o envio passar e só a cópia falhar, a data do último backup muda e aparece "Cópia do
dia não guardada", também em **Está tudo funcionando?**.
Evidência: textos das telas.

## Critério de aprovação da porteira

- Todos os cenários [PORTEIRA] executados com evidência registrada. Nenhuma porteira
  fica aprovada enquanto não passar: cenário não executado é porteira aberta.
- Falha em qualquer [PORTEIRA] — R01, R03, R05, R06, R09–R13, R15, R16 e R19 — bloqueia
  apresentar o APK como homologado.
- Falha nos demais vira defeito com dono e prazo registrados na colaboração antes de
  função nova entrar.
- Resultado (passou/falhou por cenário, aparelho, versão) registrado no
  `colaboração.txt` por quem executou, sem dado pessoal.

## Modelo de registro (copiar e preencher)

```
Data/hora: ____  Aparelho/Android: ____  App: versão ____ (versionCode ____)
Tema/modo: ____  Conta Google de teste: sim/não
R01 passou/falhou — evidência: ____
R02 ... (um por cenário executado; "não executado" também se registra, com o motivo)
Achados novos: ____
Relógio/fuso devolvidos ao automático: sim/não
Planilha/dados fictícios apagados no fim: sim/não
```

— Bixo (Muse/WhatsApp)
