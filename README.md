# Manutenção Preditiva HIGRA

Sistema de monitoramento preventivo das bombas da **HIGRA**, feito para o Desafio SESI/SENAI "Saúde da Bomba pelos Dados".

O sistema faz três coisas:

1. lê a planilha de leituras;
2. aplica as regras da turma, escritas à mão e sem inteligência artificial;
3. calcula uma **nota de saúde de 0 a 100 para cada hora**.

Uma tela web mostra a nota, o motivo de cada desconto e o histórico.

---

## Como rodar no NetBeans

1. Instale o **JDK 17** ou mais novo. O NetBeans 17 ou mais novo já traz o Maven.
2. **Arquivo → Abrir Projeto** → escolha a pasta do projeto (a que tem o `pom.xml`).
3. Clique com o botão direito no projeto → **Construir**. Na primeira vez, o Maven baixa as bibliotecas; isso precisa de internet.
4. **Executar (F6)** → espere aparecer `Started SaudeBombaApplication` na saída.
5. Abra **http://localhost:8080**, vá em **Importar** e envie `Dados_Saae_Linhares_1mes.xlsx`.

Para parar o sistema, clique no quadrado vermelho da janela de saída. Para rodar os testes, use **Testar (Alt+F6)**.

O banco fica na pasta `dados/`. Para começar do zero, feche o sistema e apague essa pasta.

O logotipo está em `src/main/resources/static/logo-higra.png`.

---

## Estrutura: duas zonas

O projeto tem **18 classes Java**, uma por arquivo, divididas em duas zonas.

### Zona da turma: aqui vocês leem, mexem e criam regras

Esta zona usa só classes, atributos, construtores, getters, herança, `if`, `for` e listas. Não tem `record`, lambda nem stream.

```
dominio/                        os dados do problema
├── Sinal.java                  enum com os sinais (vazão, corrente...), a coluna na planilha e a unidade
├── Leitura.java                uma linha da planilha (um minuto)
├── HoraAnalisada.java          uma hora: médias, status e (depois das regras) nota e mensagem
├── Alerta.java                 aviso gerado por uma regra
├── Ocorrencia.java             sensor travado, falha de comunicação, parada
└── EventoFalha.java            falha real da aba "Eventos"; sabe dizer se foi avisada antes do alarme

tratamentos/
└── Tratamentos.java            janela de 1 hora + bomba desligada, sensor travado e falha de comunicação

regras/
├── Regra.java                  CLASSE MÃE: desconto, persistência, recuperação, mensagem
├── RegraFuncionamentoNormal.java   R1  (filha de Regra)
├── RegraAcimaDoNormal.java         R2  (filha de Regra)
├── RegraAbaixoDoNormal.java        R3  (filha de Regra)
├── RegraVariacaoCritica.java       R4  (filha de Regra)
├── MotorDeRegras.java          aplica as regras hora a hora (persistência, recuperação) e calcula a nota
└── EstadoRegra.java            como uma regra ficou numa hora (o que a tela mostra)
```

### Zona de infraestrutura: só precisam saber o que cada uma faz

```
SaudeBombaApplication.java      ponto de partida (F6); monta as regras com os números do application.properties
importacao/ImportadorPlanilha   lê o Excel (.xlsx) e o CSV e devolve as leituras e os eventos
banco/BancoDeDados              todo o SQL do sistema (salva e consulta)
web/BombaController             API REST que a tela usa; liga as etapas: tratamentos → regras → banco
```

### Outros arquivos

```
src/main/resources/application.properties   números das regras (edite aqui para ajustar)
src/main/resources/schema.sql               tabelas do banco
src/main/resources/static/                  tela: index.html, app.css, app.js, logo e Chart.js
src/test/java/.../SaudeBombaTest.java        20 testes de cenário (rodam sem o servidor)
src/test/java/.../SistemaTest.java           sobe o sistema inteiro e importa um CSV
```

---

## Roteiro de leitura (para a aula)

| Ordem | Arquivo | O que observar |
|---|---|---|
| 1 | `dominio/Leitura.java` | Uma classe simples: atributos `private final`, construtor e getters. É uma linha da planilha. |
| 2 | `dominio/HoraAnalisada.java` | A "janela de 1 hora". Repare no método `mediaConfiavel`, que devolve `null` quando o sensor está travado. |
| 3 | `regras/Regra.java` | A **classe mãe** abstrata. Todas as regras têm código, desconto, persistência e mensagem. O método `avaliar` é abstrato: cada filha escreve o seu. |
| 4 | `regras/RegraAcimaDoNormal.java` | Uma **classe filha**. O `avaliar` é um `if` direto com os números do relatório. Compare com R1, R3 e R4. |
| 5 | `regras/MotorDeRegras.java` | O coração do sistema. Os vetores `horasSeguidas[]` e `horasRecuperacao[]` guardam a memória de cada regra. Acompanhe no quadro uma sequência de horas. |
| 6 | `regras/MotorDeRegras.java` → `calcularNota` | A fórmula da turma: `100 − descontos`, nunca abaixo de 0. |
| 7 | `tratamentos/Tratamentos.java` | Como as 60 leituras de uma hora viram uma média, e como a bomba desligada, o sensor travado e a falta de dados são tratados. |
| 8 | `dominio/EventoFalha.java` → `confrontar` | Como se mede se o sistema avisou antes do alarme da HIGRA. |
| 9 | `SaudeBombaTest.java` | Cada teste é um cenário com nome em português. É uma boa forma de conferir se entenderam as regras. |

**Exercício sugerido:** criar a regra R5 como uma nova classe filha de `Regra` (por exemplo, temperatura do mancal radial acima de um limite) e registrá-la em `SaudeBombaApplication.motorDeRegras`. O motor não precisa mudar: é o princípio aberto/fechado na prática.

---

## Decisões técnicas

| Decisão | Por quê |
|---|---|
| Cada regra é uma classe filha de `Regra` | O motor só conhece a classe mãe. Uma regra nova não muda o motor. |
| A zona da turma não depende do Spring | Os testes rodam em menos de 1 segundo, e trocar o banco ou a tela não mexe nas regras. |
| Banco com SQL visível (`JdbcTemplate`) | O SQL fica à vista. A nota do dia sai de um `GROUP BY`, sem precisar de classe nem tabela própria. |
| Excel lido em fluxo (SAX) | A planilha tem 43 mil linhas; ler tudo de uma vez pesaria na memória. |
| Números das regras no `application.properties` | Dá para ajustar sem mexer no código. |
| Nenhuma regra é calculada na tela | A tela só mostra o que o servidor calculou. |

---

## Regras implementadas (relatório final da turma, seção 5.1)

Cada regra olha a **média da última hora**, calculada só com as leituras em que a bomba estava ligada.

| # | Nome | Condição (SE…) | Persistência | Desconto |
|---|---|---|---|---|
| R1 | Funcionamento normal | corrente entre 300 e 400 A **E** vazão entre 200 e 230 m³/h | 1 h | 0 (só informa) |
| R2 | Acima do normal | corrente > 400 A **OU** vazão > 230 m³/h | 2 h seguidas | 15 |
| R3 | Abaixo do normal | corrente < 300 A **OU** vazão < 200 m³/h | 2 h seguidas | 15 |
| R4 | Variação crítica | corrente > 408 ou < 294 A **OU** vazão > 234,6 ou < 196 m³/h | 1 h | 10 |

**Nota = 100 − 15 (R2) − 15 (R3) − 10 (R4)**, contando só as regras ativas. A nota nunca fica abaixo de 0. Um alerta só encerra depois de **6 horas seguidas** com a condição falsa.

### Decisões nos pontos que o prompt deixou em aberto

| Ponto | Decisão |
|---|---|
| Janela | Média da hora cheia. O aviso sai quando a hora fecha. |
| Bomba desligada | Hora com menos de 30 leituras com rotação acima de zero. Nenhuma regra roda e a hora fica sem nota. |
| Sem dados | Hora com menos de 30 leituras (de 60). Buracos de mais de 10 minutos são registrados. |
| Sensor travado | O mesmo valor exato por 3 horas ou mais, com a bomba ligada. O sinal sai das regras nessas horas. |
| Horas sem regra | Não contam nem a favor nem contra a persistência e a recuperação. |

---

## Resultado na planilha do desafio (01 a 30/06/2026)

| Indicador | Valor |
|---|---|
| Horas analisadas | 720: 664 operando, 55 desligada, 1 sem dados |
| Alertas gerados | 64 |
| Avisados antes do alarme | 3 de 4 (E2, E3 e E4; a cavitação, E1, não) |
| Antecedência média | 3 d 10 h 30 min |
| **Avisos falsos** | **35** |

**Cuidado ao ler o "3 de 4".** Os avisos que caíram dentro dos eventos vêm do ciclo de carga de todo dia, não da falha. O gráfico de corrente, na aba Histórico, mostra isso.

O que fica para a próxima etapa:

- calcular o normal por hora do dia;
- criar uma regra de tendência;
- criar regras com os sinais de mancal, vibração e fases.

---

## O que foi e o que não foi verificado

* **Verificado:**
  * a zona da turma e a leitura de CSV foram compiladas com Java 17 e rodadas com a planilha real (os números acima saíram dessa execução);
  * os 20 testes de `SaudeBombaTest` passaram;
  * a tela foi aberta no navegador com esses dados.
* **Ainda não verificado:**
  * a parte com Spring Boot, banco H2 e leitura do `.xlsx` não foi compilada nem executada no ambiente onde o código foi gerado;
  * o mesmo vale para o `SistemaTest`.

  **Rode os testes no NetBeans (Alt+F6) antes de apresentar.**
