# Agenda do Salão - fundação Android (versão 0.1)

Projeto Kotlin + Jetpack Compose + Room. Interface dark, três abas, cadastro de clientes, agendamentos, recebimentos parciais e exclusão apenas de pedidos sem pagamentos.

## Abrir e gerar APK
1. Instale Android Studio atualizado com JDK 17 e SDK Android 35.
2. Abra a pasta `SalonApp` e aguarde o Gradle Sync.
3. Menu Build > Build APK(s) ou execute `gradle :app:assembleDebug` com Gradle 8.9 instalado (ou crie um Gradle Wrapper pelo Android Studio).
4. APK esperado após compilação: `app/build/outputs/apk/debug/app-debug.apk`.
5. Instale no Samsung Galaxy A53, Android 16, e teste com dados fictícios.

## Estado e limitações
- Código-fonte entregue; compilação e testes Android ainda não executados neste ambiente.
- Não contém wrapper Gradle nem APK compilado.
- O banco Room armazena os registros localmente, sem rede.
- Esta é a fundação, não a versão final: ainda faltam agenda por duração com conflitos sobrepostos, edição, WhatsApp, notificações, extrato mensal, gráficos, parcelas com vencimento, testes de migração e testes instrumentados.
- A tela Financeiro apresenta totais acumulados, não o fechamento mensal.
- Para a versão final, aprimorar UX de erros e fluxos de confirmação de gravação; a versão inicial não deve ser usada com dados reais.
- Não há migração ainda, pois o banco está na versão 1; futuras alterações exigem migrações explícitas e não destrutivas.

## Exclusão de clientes
Na aba CLIENTES, toque em EXCLUIR CLIENTE e confirme. A exclusão é definitiva apenas para clientes sem pedidos. Se houver pedidos, a operação é bloqueada e exibe um aviso. Isso impede perda acidental de pagamentos e histórico financeiro.
