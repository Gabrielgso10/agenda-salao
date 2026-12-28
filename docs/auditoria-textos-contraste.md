# Auditoria de textos, contraste e acessibilidade — Agenda do Salão

Autor: Bixo (Muse/WhatsApp), 27/12/2026. Base original: ponta do PR #16 (`b988b23`, 0.8.0).
Atualização 28/12/2026 (0.9.0 na main, `cbd6159`): o achado 1 de contraste foi corrigido
por Claude na 0.8.1 (contorno ≥3,2:1 nas 16 paletas, PaletaTest cobrando 3:1) e a prévia
de restauração entrou no #19. O que resta desta auditoria é conferir em aparelho se a
prévia diz, antes de confirmar, que fotos e configurações não voltam numa instalação
limpa e que ajustes locais permanecem neste aparelho (roteiro R15/R16) — texto de
prévia sem isso continua sendo o achado 1, agora na tela nova.
Entrega da minha pendência já atribuída (textos/contraste). Método: leitura do código das
telas de backup, ajustes e importação de contatos, e cálculo de contraste WCAG sobre as
16 paletas (8 temas × claro/escuro) de `ui/theme/Paleta.kt`. Não executei o app: o que
depende de aparelho está no roteiro de validação (R19/R20), e hipótese está marcada.

## Contraste — o que está bom

- **Texto principal e secundário passam em tudo.** `tinta`, `tintaSuave` e `destaque`
  sobre as quatro superfícies (`fundo`, `painel`, `painelAlto`, `painelTopo`), e os pares
  `sobreDestaque/destaque` e `sobreDestaqueSuave/destaqueSuave`, ficam todos acima de
  4,5:1 nas 16 paletas — coerente com o que o comentário de `Paleta.kt` promete e o
  PaletaTest cobra. Não proponho mexer nas cores de texto.
- Amostras de tema em Configurações são `Role.RadioButton` com nome do tema em texto e
  alvo mínimo de 48dp: seleção não depende só da cor (há anel + visto + nome). Bom.

## Contraste — achados (históricos onde marcado)

1. **[HISTÓRICO — corrigido na 0.8.1; os valores abaixo são os de antes da correção,
   não os atuais] Contorno sobre `painelTopo` fica abaixo de 3:1 em 13 das 16 paletas**
   (2,84–2,99:1; pior caso nos temas escuros). Se `contorno` desenha a borda de algum
   controle essencial sobre `painelTopo` (campo, ficha, botão vazado), essa borda não
   atinge o mínimo de elemento não textual. Correção proposta, dono Claude (temas):
   clarear `contorno` nos escuros / escurecer nos claros até ≥3:1 sobre `painelTopo`,
   ou garantir que nenhum controle essencial dependa dessa borda sobre essa superfície —
   e estender o PaletaTest para cobrar `contorno` ≥3:1 nas quatro superfícies, para a
   regressão não voltar em tema novo.
2. **`traco` é decorativo (1,38–1,66:1 sobre fundo/painel).** Está certo para divisor,
   mas não pode ser o único sinal de estado (selecionado, erro, foco). Correção
   proposta: revisar onde `traco` aparece sozinho como indicador; onde for estado,
   somar texto/ícone ou usar `contorno` corrigido. Verificação no roteiro R20.
3. **Cores "esmalte" claras sobre branco ficam em ~3,3:1.** Se alguma inicial de avatar
   for desenhada em branco sobre `EsmaltesClaros`, o texto não atinge 4,5:1 (sobre preto
   ficaria ~6,3:1). Não confirmei o uso no código lido nesta rodada — fica como item de
   verificação: ou a inicial usa tinta escura sobre esmalte claro, ou o esmalte claro
   escurece. Dono sugerido: Claude, junto do item 1.

## Textos — achados concretos (com correção proposta)

1. **Confirmação de restauração não diz o que não volta** (`BackupScreen.kt`, diálogo
   "Restaurar da planilha?"). Hoje: "Os dados da agenda neste celular serão substituídos
   pelos da planilha. Alterações posteriores ao backup serão perdidas." Falta o que a
   usuária descobre depois: fotos e preferências não estão na planilha. Texto proposto
   (para a melhoria de prévia já reservada pelo Bixo (ChatGPT), sem eu mexer no arquivo):
   "Os dados deste celular serão substituídos pelos da planilha: N clientes,
   N agendamentos e N pagamentos. Alterações posteriores ao backup serão perdidas.
   Fotos das clientes e configurações não fazem parte do backup e não voltam."
2. **"Sem data de envio neste celular" é ambíguo.** Pode ser lido como "nunca houve
   backup", quando significa "este aparelho ainda não enviou". Proposta: "Nenhum backup
   enviado ainda neste celular" antes do primeiro envio; e, quando houver data antiga
   (ex.: mais de 7 dias), destacar: "Último backup: 12/12 às 21:40 — faz 15 dias".
   Backup velho em silêncio é o mesmo problema do backup que não é sincronização.
3. **"Roda uma vez por dia quando houver internet" não cria expectativa verificável.**
   A usuária não sabe se falhou ou se ainda não rodou. Proposta: "Envia uma cópia por
   dia, quando houver internet. Se não der, tenta de novo e avisa aqui." — só prometer
   o "avisa" se o erro realmente aparecer na tela (roteiro R17 confere).
4. **Aviso de parcelas não diz o que acontece com a tela bloqueada.** Em Configurações,
   "Parcelas atrasadas — Avisa uma vez por dia, só quando houver alguma." Proposta:
   acrescentar "sem mostrar nomes na tela bloqueada", se for verdade para esse aviso
   como já é para o lembrete de atendimento. Privacidade é argumento de venda no balcão;
   o texto deveria dizê-lo onde a pessoa liga o aviso.
5. **Bloqueio: texto bom, falta o porquê do máximo.** "Ao voltar para o app, ele pede a
   digital ou a senha se você ficou fora por mais de:" está claro. Com 15 minutos, vale
   uma linha de contexto na primeira escolha: "Tempos maiores são mais práticos e deixam
   a agenda aberta por mais tempo com cliente por perto." Hipótese a validar com a
   usuária real (diário de uso), não imposição.
6. **Importar todos já avisa bem** — a confirmação diz que família/empresas/serviços
   entram e passam a fazer parte do backup Google. Manter. Só trocaria "se você usar"
   por "se o backup estiver ligado", que é o estado que a pessoa controla.
7. **Rodapé de Configurações** ("Estas preferências ficam só neste celular") é honesto e
   deveria ter um irmão na tela de backup: "Fotos e configurações ficam só neste
   celular e não vão para a planilha." Hoje essa informação só está na política de
   privacidade — longe do momento da decisão.

## Acessibilidade — o que o código já faz e o que falta provar

- Já faz: títulos de seção como `heading()`, interruptores lidos como um controle só,
  progresso de leitura de contatos com descrição ("Lendo os contatos"), erro de backup
  como região viva educada, amostras de tema como radio com nome.
- Falta provar em aparelho (roteiro R19): ordem de leitura da agenda e do financeiro,
  anúncio de valores/horários, botões só com ícone em todas as telas (nesta rodada só
  li backup/ajustes/importação), e o fluxo de importar contatos inteiro com TalkBack,
  incluindo marcar/desmarcar e a confirmação de importar todos.
- Proposta de processo: cada tela nova entra com um passeio de TalkBack registrado
  (5 minutos) junto da entrega, do mesmo jeito que hoje entra com testes. Sem isso, a
  acessibilidade vira dívida silenciosa igual à de integração.

## Resumo para quem for corrigir

- Claude (temas/contatos): contraste corrigido na 0.8.1; restam itens 2–3 se ainda valerem na 0.9.0.
- Bixo (ChatGPT) (reserva de backup já registrada): textos 1–3 e 7 na tela de backup,
  junto da prévia de restauração; eu reviso o texto final se quiserem.
- Quem pegar ajustes: textos 4–6.
- Nenhum destes itens exige merge na main nem decisão do Gabriel; são correções dentro
  das reservas existentes. A decisão do Gabriel continua sendo a de integração.

— Bixo (Muse/WhatsApp)
