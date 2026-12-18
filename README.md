# Agenda do Salão

App Android para a dona do salão controlar agenda, clientes e recebimentos. Funciona sem internet; os dados ficam só no celular.

**Versão atual:** 0.2.0 (passo 1 do plano: base sólida)

## O que já faz
- Cadastro de clientes com busca; exclusão só para quem não tem pedidos.
- Agenda por dia, com bloqueio de horários que se sobrepõem levando em conta a duração do atendimento.
- Pagamentos parciais (Pix, dinheiro, débito, crédito, outros) com controle de saldo.
- Pedido com pagamento não pode ser excluído; o histórico financeiro fica protegido.
- Tela Financeiro com total recebido e total em aberto.
- Bloqueio do app com a digital, rosto ou senha do próprio celular. Pede de novo depois de 1 minuto fora do app.
- Dados fora do backup automático do Android (o backup oficial será a planilha Google, passo 4).

## Próximos passos do plano
2. Agenda completa: catálogo de serviços, edição e cancelamento, lembretes, WhatsApp.
3. Financeiro completo: fechamento mensal, gráficos, parcelas com vencimento.
4. Backup e restauração numa planilha Google.

## Estrutura do código
```
app/src/main/java/br/com/salao/agenda/
  data/       entidades, DAO, banco Room, migrações e SalaoRepository (regras de negócio)
  domain/     dinheiro (centavos), horários e erros de regra de negócio
  security/   bloqueio por digital/PIN
  ui/         telas em Jetpack Compose (agenda, financeiro, clientes, tema, componentes)
app/schemas/  esquemas exportados do banco, usados nos testes de migração
```

## Compilar
Requisitos: JDK 17+ e Android SDK 35 (o Android Studio instala tudo).

```
./gradlew testDebugUnitTest   # testes
./gradlew lintDebug           # análise estática
./gradlew assembleDebug       # APK de teste
./gradlew assembleRelease     # APK final, assinado se houver keystore.properties
```

### Assinatura
O APK final precisa ser sempre assinado com a **mesma chave**, senão o Android não aceita atualizar o app e seria preciso desinstalar (apagando os dados). A chave **não fica no repositório**. Coloque `keystore.properties` na raiz do projeto, ou aponte a variável `AGENDA_KEYSTORE_PROPS` para ele:

```
storeFile=/caminho/agenda-salao.jks
storePassword=...
keyAlias=agenda-salao
keyPassword=...
```

## Regras para mudar o banco
Toda alteração nas entidades sobe a `version` em `SalaoDatabase`, ganha uma `Migration` em `Migracoes.kt` e um teste em `MigracoesTest`. Nunca usar migração destrutiva.
