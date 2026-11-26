# Atividade de caixa branca — autenticação JDBC

**Aluna:** Ana Clara dos Reis Bauer Cesar  
**RA:** 252578  
**Cenário:** 1 — autenticação com JDBC  
**Data da análise e execução assistida:** 23/11/2026

## 1. Introdução e procedência

Esta atividade inspeciona `AutenticacaoLegada`, modela o fluxo original e compara seu comportamento com uma versão revisada. O código original foi transcrito da imagem fornecida pelo professor, enviada pela aluna. Foram preservados comandos, comentário didático, nomes e numeração das linhas 1 a 42; apenas espaços de indentação podem variar. A imagem recebida está em `original/cenario-fornecido.png`. O checksum da transcrição está em `evidencias/original.sha256`.

Os testes descritos aqui foram executados neste ambiente de preparação com assistência de IA, em Java 21, com JDBC simulado. Os logs são reais dessa execução; não são capturas de execução no computador da aluna. A aluna deve revisar a análise, compreender os testes e reproduzi-los antes de entregar conforme as regras da disciplina.

A senha embutida no original é o valor didático fornecido pelo professor; não representa credencial real configurada neste projeto. Não há conexão com o Supabase da atividade anterior.

## 2. Organização e execução

- `original/`: código-base transcrito sem correções e imagem de origem.
- `revisado/`: implementação revisada.
- `testes/`: programa de testes e comandos reproduzíveis.
- `diagramas/`: grafos PNG e fontes Graphviz DOT editáveis.
- `evidencias/`: logs, checksum, matriz CSV e verificação dos grafos/planilha.
- `PLANO_DE_TESTE.xlsx`: modelo fornecido, preenchido somente na aba `CAIXA BRANCA (ESTÁTICO)` — este é o nome exato existente no arquivo, embora o enunciado use “CAIXA BRANCO”.

Requisito: JDK 21 (incluindo módulo `jdk.compiler`). Não há dependências Java externas, Maven, servidor MySQL ou conexão de rede nos testes. No Linux/macOS/Git Bash:

```bash
bash testes/executar.sh
```

No Windows PowerShell, dentro da pasta do projeto:

```powershell
New-Item -ItemType Directory -Force build | Out-Null
java com.sun.tools.javac.Main -encoding UTF-8 -d build original/AutenticacaoLegada.java revisado/AutenticacaoRevisada.java testes/Testes.java
java -cp build Testes
```

O programa usa as classes original e revisada. A revisão é executada pelos testes R01–R16. O programa encerra com erro se alguma asserção não for satisfeita. O script Bash grava `evidencias/testes.txt` e `evidencias/java-version.txt`. Um JRE sem compilador não basta; uma instalação de JDK também permite usar `javac` no lugar de `java com.sun.tools.javac.Main`.

Para gerar novamente as imagens dos grafos, instalar Graphviz e executar:

```bash
dot -Tpng diagramas/abrirConexao.dot -o diagramas/abrirConexao.png
dot -Tpng diagramas/autenticar.dot -o diagramas/autenticar.png
python3 testes/verificar_grafos.py
```

## 3. Análise estática

O relatório detalhado está na [planilha](PLANO_DE_TESTE.xlsx), na única aba autorizada. Foram mantidas as cinco colunas do modelo: categoria no ITEM, localização/ocorrência/severidade/risco no ARTEFATO COM ERRO, e recomendação na coluna de correções. Respostas positivas e itens não aplicáveis também contêm justificativas. As demais abas, incluindo exemplos originais do modelo, foram preservadas e **não fazem parte da análise deste cenário**.

| ID | Categoria | Localização | Severidade e justificativa |
|---|---|---|---|
| AE01 | Documentação | Classe e métodos, L6–41 | Baixa: dificulta manutenção, sem impacto direto isolado. |
| AE02 | Nomenclatura e organização | Classe, atributos e métodos, L7–41 | Baixa: risco de entendimento incompleto. |
| AE03 | Laços e condição de parada | autenticar, L29 | Baixa: sem defeito de laço neste código. |
| AE04 | Conexão nula | abrirConexao L12–19; autenticar L23,27,33 | Alta: indisponibilidade confundida com credencial incorreta. |
| AE05 | Inicialização e estado persistente | Atributos L8–9; autenticar L29–36 | Crítica: nova tentativa inválida pode ser aceita. |
| AE06 | Tratamento de exceções | abrirConexao L16–18; autenticar L33–35 | Alta: falhas operacionais tornam-se invisíveis. |
| AE07 | Injeção SQL | autenticar L24–25,28 | Crítica: entrada pode alterar a consulta e contornar autenticação. |
| AE08 | Credencial fixa e privilégio | abrirConexao L14 | Alta: conta administrativa e segredo acoplado ao código. |
| AE09 | Senha comparada diretamente | autenticar L24–25 | Alta: comprometimento de senhas se o banco armazenar os valores diretamente. |
| AE10 | Fechamento de recursos | autenticar L23,27–28,36 | Alta: esgotamento de conexões e cursores. |
| AE11 | Validação e limites | autenticar L22–25 | Média: consultas desnecessárias e comportamento ambíguo. |
| AE12 | Identidade e duplicidade | autenticar L29–31; getUltimoUsuario L39–40 | Média: identidade ambígua ou nome nulo. |
| AE13 | Concorrência e responsabilidades | Atributos L8–9; autenticar L22–36 | Alta se a instância for compartilhada: mistura de sessões. |

O `NullPointerException` provocado pela conexão nula é capturado por `catch(Exception)`, porém ignorado. Portanto, a ocorrência é tratamento inadequado, e não exceção necessariamente não capturada. Os atributos são inicializados; o problema é seu estado não ser reiniciado entre tentativas. Não existem laços, `switch` ou `break` neste original.

## 4. Convenções de modelagem

Cada método é um componente conectado (`P=1`), com entrada e saída explícitas. Comandos sequenciais podem formar blocos, mas chamadas JDBC que podem desviar ao `catch` são separadas. `try` não é decisão por si só; o nó que executa a operação tem uma aresta normal e uma excepcional. Os `return` aparecem como nós com aresta para a saída comum.

Exceções modeladas:

- `abrirConexao`: `SQLException` em `DriverManager.getConnection`, inclusive driver inexistente, autenticação do banco recusada ou indisponibilidade. Uma aresta ao `catch` representa essas causas com o mesmo destino.
- `autenticar`: `SQLException` em `createStatement`, `executeQuery`, `next` e `getString`; `NullPointerException` em `createStatement` quando a conexão é nula. As duas causas desse último nó compartilham uma única aresta para o mesmo `catch`, sem multiarestas.
- Não se modelam falhas de VM (`OutOfMemoryError`, por exemplo), que não são capturadas por `Exception`, nem comportamentos arbitrários de drivers que violem seu contrato, como devolver `ResultSet` nulo. Atribuições simples e construção da string não têm arestas excepcionais neste modelo.

A chamada de `abrirConexao` é um nó no grafo de `autenticar`, sem expandir seu grafo interno. Seu erro JDBC já é capturado no método chamado e retorna null; o efeito reaparece como NPE no nó 4 de `autenticar`. Isso explica a interação sem contar duas vezes a mesma decisão intraprocedural.

Uma ferramenta que conte somente o `if` pode informar 1 e 2 para os métodos, respectivamente. Esses valores não correspondem aos grafos aqui desenhados, pois omitem as arestas excepcionais exigidas no escopo.

### Grafo de `abrirConexao`

![Fluxo de abrirConexao](diagramas/abrirConexao.png)

[Arquivo-fonte DOT](diagramas/abrirConexao.dot)

| Nó | Operação |
|---|---|
| 1 | Entrada |
| 2 | conexao = null (L12) |
| 3 | url didática (L14) / try |
| 4 | getConnection(url) (L15) |
| 5 | catch Exception (L16–18) |
| 6 | return conexao (L19) |
| 7 | Saída |

Arestas identificadas: e1: 1→2; e2: 2→3; e3: 3→4; e4: 4→6 (sucesso); e5: 4→5 (SQLException); e6: 5→6; e7: 6→7.

### Grafo de `autenticar`

![Fluxo de autenticar](diagramas/autenticar.png)

[Arquivo-fonte DOT](diagramas/autenticar.dot)

| Nó | Operação |
|---|---|
| 1 | Entrada |
| 2 | abrirConexao() (L23) |
| 3 | Construir SQL (L24–25) |
| 4 | createStatement() (L27) / try |
| 5 | executeQuery(sql) (L28) |
| 6 | resultado.next()? (L29) |
| 7 | ultimoUsuario = getString (L30) |
| 8 | autenticado = true (L31) |
| 9 | catch Exception (L33–35) |
| 10 | return autenticado (L36) |
| 11 | Saída |

Arestas identificadas: e1: 1→2; e2: 2→3; e3: 3→4; e4: 4→5 (sucesso); e5: 4→9 (SQLException / NPE); e6: 5→6 (sucesso); e7: 5→9 (SQLException); e8: 6→7 (true); e9: 6→10 (false); e10: 6→9 (SQLException); e11: 7→8 (sucesso); e12: 7→9 (SQLException); e13: 8→10; e14: 9→10; e15: 10→11.

## 5. Complexidade ciclomática

| Método | N | E | P | E − N + 2P | Verificação alternativa |
|---|---:|---:|---:|---:|---|
| abrirConexao | 7 | 7 | 1 | 7 − 7 + 2 = **2** | 1 + (2−1) no nó 4 = 2 |
| autenticar | 11 | 15 | 1 | 15 − 11 + 2 = **6** | 1 + (2−1) nó 4 + (2−1) nó 5 + (3−1) nó 6 + (2−1) nó 7 = 6 |

A verificação usa `1 + Σ(grau de saída − 1)` nos nós com mais de uma saída. O nó 6 de autenticar possui três saídas: verdadeiro, falso e exceção; contribui com 2. Não foi usada contagem visual de regiões, pois cruzamentos das setas no desenho não representam novos nós. Não há `switch`; se houvesse, seriam contabilizadas suas saídas efetivas, não simplesmente “um switch = uma decisão binária”.

## 6. Caminhos básicos independentes

Cada caminho é um vetor de incidência das arestas. A eliminação gaussiana racional desses vetores confirmou postos 2 e 6, iguais a V(G). O arquivo `evidencias/grafos.json` contém nós, arestas, caminhos e contagens. O verificador em `testes/verificar_grafos.py` reproduz a checagem.

| Caminho | Nós percorridos | Condição de execução | Teste |
|---|---|---|---|
| C1 | 1→2→3→4→6→7 | Conexão criada | L01 |
| C2 | 1→2→3→4→5→6→7 | getConnection lança SQLException | L02 |
| A1 | 1→2→3→4→5→6→10→11 | Consulta sem linha; instância nova | L03 |
| A2 | 1→2→3→4→5→6→7→8→10→11 | Consulta com linha e nome legível | L04 |
| A3 | 1→2→3→4→9→10→11 | createStatement lança exceção ou conexão nula | L05 / L09 |
| A4 | 1→2→3→4→5→9→10→11 | executeQuery lança SQLException | L06 |
| A5 | 1→2→3→4→5→6→9→10→11 | next lança SQLException | L07 |
| A6 | 1→2→3→4→5→6→7→9→10→11 | getString lança SQLException | L08 |

Em relação ao primeiro caminho de cada conjunto, os seguintes introduzem desvios com arestas novas; a checagem de posto confirma a independência. Não há iterações a enumerar. Os caminhos descrevem fluxo, mas não bastam para detectar dependências entre chamadas: L10 testa duas chamadas sobre a mesma instância, A2 seguido de A1, demonstrando o estado residual.

## 7. Matriz de testes e resultados

Pré-condição geral: processo isolado, `DriverFalso` registrado para a URL didática, dados sintéticos e nenhum driver MySQL real no classpath. No legado, as operações passam pelo código original e por `DriverManager`; não foi necessário alterar a classe. Na revisão, usa-se o fornecedor de conexões injetado. O banco falso controla linhas e exceções e registra SQL, parâmetros e fechamento. Ele **não interpreta SQL**, portanto L11 comprova concatenação insegura e R05 comprova separação de parâmetros, sem alegar exploração real em MySQL.

A senha sintética válida dos testes é `SenhaTeste!`; o hash é calculado por PBKDF2 no início da execução. Salt fixo é usado apenas para teste determinístico. Para cadastro real, usar salt aleatório único por senha. Valores “teste”, “ausente” e “Pessoa Teste” são fictícios.

Evidência comum: [log de execução](evidencias/testes.txt), com uma linha identificada por ID; implementação em [Testes.java](testes/Testes.java). A matriz também está em [CSV](evidencias/matriz-testes.csv).

**Distinção de status:** no runner, PASSOU significa que o comportamento observado corresponde à asserção escrita. L10–L13 são testes de caracterização que confirmam defeitos e, por isso, aparecem como FALHOU na coluna de conformidade funcional abaixo, embora suas asserções tenham passado.

| ID | Método | Caminho(s) | Entrada | Pré-condição | Resultado esperado | Resultado observado | Situação | Evidência |
|---|---|---|---|---|---|---|---|---|
| L01 | abrirConexao | C1 | URL do original | Driver devolve conexão | Conexão não nula | Conexão não nula | Passou | evidencias/testes.txt — L01 |
| L02 | abrirConexao | C2 | URL do original | Falha abrir | Caracterizar retorno null | null; causa descartada | Passou (caracterização) | evidencias/testes.txt — L02 |
| L03 | autenticar | A1 | teste / errada | Nova instância, zero linhas | false | false | Passou | evidencias/testes.txt — L03 |
| L04 | autenticar | A2 | teste / SenhaTeste! | Uma linha | true e nome | true / Pessoa Teste | Passou | evidencias/testes.txt — L04 |
| L05 | autenticar | A3 | teste / SenhaTeste! | Nova instância; SQLException em create | Caracterizar false silencioso | false; erro ocultado | Passou (caracterização) | evidencias/testes.txt — L05 |
| L06 | autenticar | A4 | teste / SenhaTeste! | Nova instância; SQLException em execute | Caracterizar false silencioso | false; erro ocultado | Passou (caracterização) | evidencias/testes.txt — L06 |
| L07 | autenticar | A5 | teste / SenhaTeste! | Nova instância; SQLException em next | Caracterizar false silencioso | false; erro ocultado | Passou (caracterização) | evidencias/testes.txt — L07 |
| L08 | autenticar | A6 | teste / SenhaTeste! | Nova instância; SQLException em get | Caracterizar false silencioso | false; erro ocultado | Passou (caracterização) | evidencias/testes.txt — L08 |
| L09 | ambos | C2 + A3 | teste / x | Conexão falha | Caracterizar false após NPE capturada | false; nenhuma exceção ao chamador | Passou (caracterização) | evidencias/testes.txt — L09 |
| L10 | autenticar | A2 depois A1 | válido depois outro / errada | Mesma instância; remover linha depois do sucesso | Recusar segunda tentativa e limpar nome | true e nome anterior | FALHOU (defeito confirmado) | evidencias/testes.txt — L10 |
| L11 | autenticar | A2 | usuário com aspas, OR e comentário | Driver captura texto sem interpretar | Entrada não altera texto da SQL | Entrada inserida diretamente na SQL | FALHOU (defeito confirmado) | evidencias/testes.txt — L11 |
| L12 | autenticar | A2 | Dados de L11 | Após execução de L11 | Três recursos fechados | Nenhum dos três fechado | FALHOU (defeito confirmado) | evidencias/testes.txt — L12 |
| L13 | autenticar | A1 | null / null | Zero linhas | Rejeitar antes da consulta | Consulta contém literal null entre aspas | FALHOU (defeito confirmado) | evidencias/testes.txt — L13 |
| R01 | autenticar revisado | Não se aplica ao grafo original | teste / SenhaTeste! | Hash válido e uma linha | true e fechamento completo | true; três recursos fechados | Passou | evidencias/testes.txt — R01 |
| R02 | autenticar revisado | Regressão de L10 | teste / errada | Mesma instância após R01 | false e nome limpo | false e nome vazio | Passou | evidencias/testes.txt — R02 |
| R03 | autenticar revisado | Equivalente funcional A1 | ausente / x | Zero linhas | false | false | Passou | evidencias/testes.txt — R03 |
| R04 | autenticar revisado | Validação nova | null, vazio, usuário branco, 101/1025 caracteres | Contador antes da chamada | false sem abrir conexão para cada par | Todos recusados; contador igual | Passou | evidencias/testes.txt — R04 |
| R05 | autenticar revisado | Regressão de L11 | usuário com aspas, OR e comentário / x | Zero linhas | false; SQL fixa e parâmetro exato | false; placeholder e entrada separada | Passou | evidencias/testes.txt — R05 |
| R06 | autenticar revisado | Limites novos | usuário 100; senha 1024 caracteres | Zero linhas | Validação permite consulta; false | Uma abertura; false | Passou | evidencias/testes.txt — R06 |
| R07 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em abrir | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R07 |
| R08 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em nula | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R08 |
| R09 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em create | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R09 |
| R10 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em execute | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R10 |
| R11 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em next | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R11 |
| R12 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em get | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R12 |
| R13 | revisado | Desvio excepcional revisado | teste / SenhaTeste! | Falha simulada em close | SQLException; nome vazio; conexão fechada se criada | Exceção recebida; estado limpo; fechamento verificado | Passou | evidencias/testes.txt — R13 |
| R14 | verificarSenha / autenticar | Validação de hash | teste / SenhaTeste! | Hash malformado | SQLException e três recursos fechados | Conforme esperado | Passou | evidencias/testes.txt — R14 |
| R15 | autenticar revisado | Duplicidade | teste / SenhaTeste! | Duas linhas | SQLException | SQLException | Passou | evidencias/testes.txt — R15 |
| R16 | autenticar revisado | Integridade de cadastro | teste / SenhaTeste! | Nome null | SQLException | SQLException | Passou | evidencias/testes.txt — R16 |

### Condições externas e estratégia de simulação

Timeout, queda de conexão entre leitura e execução e falhas em `next`/`getString` são difíceis de induzir de forma estável em banco externo. O driver falso e os proxies JDBC injetam `SQLException` precisamente nesses pontos. O caso L09 conecta a falha de abertura ao caminho A3; R07–R13 verificam propagação e liberação de recursos. Essa estratégia testa controle e contrato, mas não substitui teste de integração com o driver e schema reais.

## 8. Correções e comparação

| Aspecto | Original | Revisado | Evidência |
|---|---|---|---|
| SQL | Concatenação de entradas | SQL fixa com PreparedStatement e setString | L11, R05 |
| Resultado entre tentativas | boolean persistente aceita tentativa seguinte indevidamente | Retorno local e nome reiniciado antes da validação | L10, R01–R02 |
| Conexão | URL/credencial fixa, erro retorna null | Fornecedor injetado, configuração externa opcional e SQLException | L02, L09, R07–R08 |
| Recursos | Sem fechamento | try-with-resources em Connection, Statement e ResultSet | L12, R01, R09–R14 |
| Senha | Comparação direta sem hash visível | Verificação PBKDF2-HMAC-SHA256 com salt e comparação constante | R01, R02, R14 |
| Entrada | null e vazios chegam à consulta | Validação de presença e limites | L13, R04, R06 |
| Erros | Captura genérica vazia | Propagação de SQLException com causa | R07–R16 |
| Legibilidade | Mistura operação e estado, sem contrato | Contratos documentados, configuração e verificação separadas | Revisão do código |
| Estado concorrente | Não documentado, inseguro se compartilhado | Restrição explícita de uma instância por fluxo; ainda não thread-safe | Limitação documentada |

Os valores **2 e 6 são exclusivamente do original**. A revisão acrescenta validações, verificação de hash e desvios de fechamento automático; não se afirma redução de V(G). Não foi construído um grafo expandido da revisão nem calculado um valor comparável para ela. A melhoria é demonstrada por comportamento e gerenciamento de recursos, não por redução numérica.

### Uso opcional com MySQL real

`AutenticacaoRevisada.doAmbiente()` lê `DB_URL`, `DB_USER` e `DB_PASSWORD`; o driver JDBC deve estar instalado no classpath pelo responsável pelo ambiente. Usar usuário restrito com SELECT, nunca root. A tabela revisada requer `usuario` único, `nome` obrigatório e `senha_hash` no formato documentado na classe. A revisão não é compatível diretamente com uma coluna `senha` em texto puro: exige migração e redefinição segura de senha. O projeto não cria contas reais e não contém programa de cadastro. O caminho com banco real não foi executado.

PBKDF2 foi escolhido por estar disponível na biblioteca padrão Java. Adotaram-se 600.000 iterações, hash de 256 bits e salt mínimo de 16 bytes. O teto de 2.000.000 evita custo arbitrário vindo de um registro malformado; deve ser revisto junto da política de senhas. O teste usa salt fixo sintético; em produção usar SecureRandom e salt único, nunca copiar o salt do teste.

## 9. Limitações e entrega

- Testes executados com doubles JDBC; sem MySQL real, concorrência, carga ou exploração real de SQL injection.
- Sem instrumentação de cobertura: os caminhos foram associados pelas condições controladas dos doubles e pela inspeção do código, não por relatório JaCoCo.
- Não foram testadas todas as variantes de hash malformado, `doAmbiente`, falha no fechamento individual de Statement/ResultSet, falhas de VM ou driver fora do contrato.
- A revisão ainda exige controle de tentativas, política de sessão, tratamento de mensagens na interface, auditoria sanitizada e análise de diferenças de tempo para uso em produção. Esses mecanismos estão fora deste exercício.
- O nome completo e RA foram incluídos para identificação acadêmica a pedido da aluna. Antes de publicar, observar a regra do enunciado sobre informações pessoais e ajustar a identificação pública conforme orientação docente.
- Repositório público: https://github.com/anachxz/atividade-caixa-branca. O envio do link e da planilha na plataforma da disciplina deve ser realizado pela aluna.

## 10. Conclusão

A inspeção identificou concatenação SQL insegura, estado residual de autenticação, recursos não fechados e exceções descartadas. Os grafos do original, com os desvios excepcionais declarados, têm complexidades 2 e 6 e conjuntos de caminhos independentes com esses tamanhos. As 29 verificações automatizadas reproduziram o legado e verificaram a revisão; quatro verificações de caracterização expõem não conformidades do original. A revisão corrige os riscos centrais avaliados, com limites explícitos de simulação e implantação.

## Referências

- Código-base e modelo de planilha fornecidos pela disciplina, enviados pela aluna.
- [Oracle — Using Prepared Statements](https://docs.oracle.com/javase/tutorial/jdbc/basics/prepared.html): uso de parâmetros em SQL.
- [Oracle — Processing SQL Statements with JDBC](https://docs.oracle.com/javase/tutorial/jdbc/basics/processingsqlstatements.html): recursos JDBC e try-with-resources.
- [OWASP — Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html): derivação de senhas e parâmetros de PBKDF2. Consulta em 23/11/2026.
