# Roteiro: backup e restauração entre duas instalações

Use só dados fictícios e uma conta Google de teste. **Não desinstale o app do celular do salão**: isso apaga os dados dele.

## Antes de começar

- Dois aparelhos (A e B) com Google Play Services, internet e sem dados reais no app.
- O mesmo APK **release assinado** nos dois. O APK de debug do CI tem outra assinatura e o Google recusa a autorização.
  Para conferir: `apksigner verify --print-certs agenda-salao.apk` deve mostrar o SHA-1 cadastrado no cliente OAuth Android.
- No projeto do Google Cloud: Sheets API e Drive API ativadas, cliente OAuth do tipo Android com o pacote `br.com.salao.agenda` e o SHA-1 acima.
  Se a tela de consentimento estiver em modo de teste, inclua a conta de teste na lista de usuários.
- Anote modelo e Android de cada aparelho, versão do app, commit e horário.

## Passos

| # | Aparelho | Ação | Esperado |
|---|---|---|---|
| 1 | A | Cadastrar as clientes "Teste Um" e "Teste Dois", 1 serviço, 3 agendamentos futuros, 1 pagamento parcial e 1 parcelamento em 2x | Tudo aparece nas telas |
| 2 | A | Backup > Conectar e criar planilha de backup, e **cancelar** o consentimento | "A conexão com a conta Google não foi concluída…"; nenhuma planilha conectada nem criada no Drive |
| 3 | A | Repetir e autorizar | "Backup salvo na planilha."; uma única planilha no Drive, com 6 abas |
| 4 | A | Abrir a planilha no Drive e copiar o link | - |
| 5 | B | Cadastrar a cliente "Descartável" | - |
| 6 | B | Restaurar backup existente, colar o link, e tocar em Cancelar antes de Ver prévia | "Descartável" continua; nenhuma planilha conectada |
| 7 | B | Repetir, tocar em Ver prévia e cancelar o consentimento do Google | Igual ao passo 6. Se o Google não pedir consentimento, registrar BLOQUEADO |
| 8a | B | Repetir e autorizar com a mesma conta de A | Abre "Restaurar esta cópia?" com a data da cópia e as quantidades iguais às de A; "Descartável" continua |
| 8b | B | Tocar em Cancelar | Nada muda; "Descartável" continua |
| 8c | B | Colar o link e pedir a prévia de novo, e tocar em Restaurar | "Dados restaurados da planilha."; "Descartável" sumiu; registros, pagamento, saldo e parcelas iguais aos de A |
| 9 | B | Tocar em Abrir a planilha | Mesmo ID do link do passo 4; "geradoEm" na aba Info não mudou (a restauração não envia nada) |
| 10 | A | Excluir 1 agendamento sem pagamento e fazer backup | A aba Agendamentos tem 1 linha a menos, sem sobra no fim |
| 11 | B | Restaurar dados da planilha, conferir a prévia e tocar em Restaurar | A prévia mostra 1 agendamento a menos; o agendamento excluído não volta |
| 12 | B | Na planilha, trocar a célula D2 da aba Agendamentos por `DATA_INVALIDA` e pedir a prévia | A prévia não abre. Mensagem "Aba Agendamentos, linha 2: data inválida…"; nada muda no app |
| 13 | A | Fazer backup de novo | A planilha volta ao normal e B consegue restaurar |
| 14 | B | Desconectar e restaurar pelo link com **outra** conta Google | "A planilha de backup não foi encontrada…"; os dados de B não mudam |
| 15 | A | Em myaccount.google.com, remover o acesso do app; fazer backup duas vezes | O app volta a pedir consentimento, no máximo depois de uma mensagem para tentar de novo |

## Registro

Para cada passo: PASSOU, FALHOU (com a mensagem exata) ou BLOQUEADO (com o motivo). Não registre e-mail da conta, link da planilha nem token.

## Reconexão com dados fictícios

Use uma planilha descartável criada pelo app e duas contas de teste. Não registre identificadores, links ou tokens.

- Com uma cópia concluída e envio diário ligado, desconecte. Confira a explicação, a data do envio anterior e a planilha ainda presente no Drive. Cancele a escolha de criar outra e confirme que nenhum arquivo foi criado.
- Retome com a mesma conta. Confira o mesmo arquivo, sem duplicação, e envio diário desligado. Só aceite substituir a cópia se os dados deste celular forem os pretendidos.
- Compartilhe a planilha de teste com a segunda conta como editora. Selecione essa conta no Google e tente retomar. Sem conseguir selecionar e comprovar a troca, registre BLOQUEADO. Confira que a planilha original não mudou. Só crie outra pela escolha explícita.
- Com o arquivo de teste na lixeira ou acesso revogado, confira que a tentativa manual e a automática não criam outra planilha. Repita com o vínculo de uma instalação anterior à atualização.
- Na falta de acesso à API do Drive, o app deve impedir a escrita. Com a conexão restabelecida, repita o envio para o mesmo destino. Confira que a restauração ainda exige prévia e confirmação.

### Antes do APK 0.10.1

- Confirmar Drive API ativa com o mesmo escopo `drive.file`. Em instalação de teste com cópia anterior, atualizar sem limpar dados, conferir vínculo e data, enviar à mesma planilha e verificar que não surgiu outra. Validar também envio automático autorizado no vínculo antigo.
- Em ambiente de teste, simular recusa de `about.get(fields=user(permissionId))` antes da criação. Não deve haver pedido de criação ao Sheets. Se o pedido de criação ficar sem resposta, conferir o Drive antes de criar de novo, pois o arquivo pode existir sem o app conhecer o ID.
- Desconectar A, criar B e interromper o primeiro envio depois de obter o ID. Reabrir, conferir a data de A e desconectar B. Confirmar que A continua disponível. Repetir o envio pendente com a conta de B, conferir que não surgiu C e que só o sucesso atualiza a data. O automático continua desligado. Repetir trocando de conta e confirmar que a escrita é bloqueada.
