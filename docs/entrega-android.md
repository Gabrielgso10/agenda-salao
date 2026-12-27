# Verificação de entrega Android

Aprovar a versão só depois de registrar cada resultado em colaboração.txt na main. Registrar commit, versão, Android e etapa, sem nomes reais, links de planilhas ou tokens.

## Preparar e instalar

1. Confira a cadeia de PRs e a assinatura da versão que já está instalada. Em máquina de desenvolvimento com JDK 21 e SDK Android 35, execute `bash gradlew testDebugUnitTest lintDebug assembleDebug`. Consulte também o [README](../README.md) para assinatura. O APK de debug é para ambiente descartável.
2. Em Android 8 ou superior, use um aparelho de teste vazio. Com ADB conectado a esse único aparelho, rode `adb install app/build/outputs/apk/debug/app-debug.apk`. Configure o PIN ou padrão nas configurações do Android e abra a Agenda do Salão. Não instale o debug sobre o release.
3. Para atualizar, confira certificado e versão com `apksigner verify --print-certs arquivo.apk` e os dados do pacote. Use um APK com a mesma assinatura e versão compatível. Faça e confirme um backup antes. Use `adb install -r arquivo.apk` no aparelho de teste. Se o Android recusar a atualização, pare e confira assinatura e versão. Não desinstale nem limpe o armazenamento.

## Atualização e privacidade

O Android não é a via de recuperação da agenda. O manifesto desativa o backup automático e exclui banco, preferências e arquivos internos da transferência. Preserve a instalação original e confirme a cópia do app antes de trocar de aparelho. Um link do Sheets identifica o arquivo, mas não concede acesso.

- Antes de atualizar, anote no aparelho de teste os códigos de dois pedidos, um ativo e um cancelado, o saldo, pagamentos e parcelas. Depois de atualizar, compare os códigos e valores pela ficha da cliente. Feche e reabra o app para verificar a persistência.
- Se houver um horário antigo como `10:00:30`, a atualização mantém o dado original. A edição mostra `10:00` e salva com precisão de minuto ao confirmar. Confira se um atendimento de uma hora permite outro às `11:00` e recusa `10:30`.
- Com PIN configurado, confira se a indisponibilidade da biometria mantém a exigência de autenticação. Volte ao app após um minuto em segundo plano. Se o aparelho não tiver bloqueio configurado, confira o aviso antes de continuar.
- Negue a permissão de notificações e verifique que não aparecem cobranças. Depois conceda a permissão e configure o Android para ocultar conteúdo sensível. Na tela bloqueada, confira que a versão pública não mostra nome, quantidade de parcelas ou valores.

## Aceitação em aparelho de teste

- [ ] Abrir, bloquear, desbloquear e reiniciar. Permitir e negar notificações em Android 13 ou mais recente. A agenda deve continuar acessível.
- [ ] Cadastrar cliente e serviço fictícios. Marcar dois horários, rejeitar uma sobreposição, reagendar e cancelar. Verificar substituição e cancelamento dos lembretes e privacidade na tela bloqueada.
- [ ] Em atendimento de R$ 100,00 registrar R$ 20,00 e parcelar o saldo em três vezes. Conferir R$ 26,68, R$ 26,66 e R$ 26,66 e o fechamento do mês.
- [ ] Atualizar uma instalação de teste mais antiga e comparar clientes, serviços, atendimentos, pagamentos e saldo. Verificar reagendamento após reiniciar.
- [ ] Executar os 15 passos do [roteiro Google](roteiro-backup-google.md) com duas instalações release de teste. Conferir também se o backup diário funciona com internet e bateria suficiente.
- [ ] Confirmar revisão cruzada, testes, lint e geração de APK no CI do commit escolhido antes de integrar.

### Conferir alarmes e cobranças sem dados reais

Use um aparelho de teste com data e hora automáticas inicialmente. Anote versão do app, Android, fuso, horário previsto e horário observado. Restaure as configurações ao final. Os alarmes são inexatos. No Android 12 ou posterior, a entrega pode demorar até uma hora ou mais com restrições de bateria. No modo Doze há também um intervalo mínimo entre disparos do mesmo app. Não é necessário liberar alarmes exatos.

1. Com as notificações e o canal habilitados, crie dois atendimentos fictícios para amanhã, às 14h e às 16h. Mova o primeiro para 15h e cancele o segundo. Reinicie e desbloqueie o aparelho. Antes de abrir o app, confira se restou um lembrete de atendimento programado para 14h30 e um alarme diário de cobrança. Em um aparelho de laboratório, confira as entradas do pacote em `adb shell dumpsys alarm`. Não compartilhe a saída completa.
2. Mude para outro fuso com uma hora de diferença. O atendimento continua às 15h locais. Confira se o instante do alarme mudou uma hora e se a cobrança continua programada para as próximas 9h locais. Ajuste a hora manualmente e repita a conferência. Atualize com APK de mesmo certificado e código de versão superior, sem desinstalar. Não deve haver duplicação.
3. Receba um lembrete e cancele o atendimento. O aviso deve sair da bandeja. Compare entrega normal e com economia de bateria. Um disparo que só chega depois do início deve ser descartado. Se faltarem menos de 30 minutos ao criar ou remarcar o atendimento, não há novo alarme.
4. Registre parcela fictícia com vencimento hoje. No dia seguinte, com o saldo aberto, confira a cobrança após as 9h e a privacidade da versão pública. Quite a parcela e confira que não há nova cobrança no próximo ciclo. No Android 13 ou posterior, repita com a permissão negada e verifique a ausência de notificações.

Referências Android sobre [alarmes inexatos](https://developer.android.com/develop/background-work/services/alarms/schedule), [eventos de relógio e fuso](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions), [Doze](https://developer.android.com/training/monitoring-device-state/doze-standby) e [permissão de notificações](https://developer.android.com/develop/ui/views/notifications/notification-permission).

## Recuperar sem perder a cópia

Preserve a instalação de origem. Evite envios automáticos simultâneos em dois aparelhos. No destino vazio, escolha **Restaurar backup existente** antes de enviar qualquer dado. Cole o link original do Drive, confira a conta e confirme apenas se puder substituir toda a agenda do destino. Compare os registros e saldos antes de ativar o backup diário em um único aparelho.

Se o acesso expirar, tente de novo e autorize a conta que criou o arquivo. Em caso de recusa, confira as permissões antes de enviar novamente. Se a validação da planilha falhar, preserve a cópia e os dados locais. Confira a aba e a linha indicadas. Refaça o backup somente a partir da instalação íntegra depois de verificar os dados. Não compartilhe o link em chamados.

### Conferir uma restauração antiga ou recusada

- A agenda usa minutos. Um horário antigo como `10:00:30` volta como `10:00`, sem avançar para o minuto seguinte.
- O app conserva pagamentos históricos em pedidos cancelados. Na ficha da cliente, abra o pedido cancelado e confira o valor. Só use **Desfazer** para corrigir um erro de lançamento. Confirme se o aviso também prevê remover o parcelamento.
- Se a restauração acusar pagamentos ou parcelas inconsistentes, mantenha a instalação de origem e a planilha original. Compare o total do pedido, a entrada, os pagamentos em ordem de lançamento e a soma das parcelas. Não apague pagamentos para forçar a importação. Se a origem estiver íntegra, gere uma cópia válida a partir dela e tente de novo no destino de teste.
- Para testar uma falha, use uma planilha descartável criada pelo app. Registre o estado do destino de teste, altere um pagamento para um valor negativo na coluna de centavos e tente restaurar. O destino deve continuar intacto. Refaça o backup na origem de teste e confirme que uma nova tentativa recupera todos os dados.
