# FIAP X: o que o Processing Worker já entrega

**Gabriel Ramos — Fase 5, FIAP.** Referência: [main após o PR #3](https://github.com/pisanohub/processing-worker/tree/ab6d481). Este guia descreve o código entregue. O contrato de integração é uma proposta separada.

O Worker transforma um vídeo em um ZIP de imagens JPEG. Hoje o desenvolvedor dispara a operação pelo IntelliJ ou pelo terminal. O vídeo pode vir do disco ou do MinIO. Não há consumidor RabbitMQ ativo: enviar um arquivo ao bucket, por si só, não inicia o processamento.

## Histórico das entregas

| Entrega incorporada à main | O que mudou |
|---|---|
| [PR #1](https://github.com/pisanohub/processing-worker/pull/1) | Java 21, Spring Boot 4.0.5, Maven Wrapper, Actuator, JaCoCo, FFmpeg, geração de JPEGs e ZIP, testes e demonstração local. |
| [PR #2](https://github.com/pisanohub/processing-worker/pull/2) | SDK MinIO 8.5.17, download e upload, Compose local, criação dos buckets e perfil minio-local. |
| [PR #3](https://github.com/pisanohub/processing-worker/pull/3) | Máquina de estados em memória, limite de tentativas, classificação de falhas e impressão do resultado no console. |

## Como o código funciona

O Spring monta as dependências em FramesConfig e MinioConfig. As regras de negócio dependem de interfaces, chamadas portas. Os adaptadores implementam essas interfaces com ferramentas concretas. Assim, um teste pode substituir o armazenamento sem alterar a conversão.

| Classe ou interface | Responsabilidade e motivo |
|---|---|
| ProcessarVideoArmazenado | Coordena o fluxo com MinIO. Valida chaves, inicia o trabalho, baixa o original em pasta exclusiva, gera e envia o ZIP. A chave remota não vira caminho local. |
| ArmazenamentoDeVideos / ArmazenamentoMinio | Separam o contrato do SDK. Fazem download por fluxo de dados e upload com tipo application/zip. |
| ExtrairFrames / ExtratorDeFrames | Verificam leitura, isolam cada execução em uma pasta e devolvem os caminhos dos JPEGs em ordem. Resultado vazio é erro. |
| ExtratorFfmpeg | Executa FFmpeg com ProcessBuilder, sem concatenar comandos de shell. Usa fps=1, qualidade 2 e nomes como frame_000001.jpg. Interrompe o processo se exceder o tempo. |
| GerarZipDoVideo / CompactadorDeFrames / CompactadorZip | Copiam uma imagem por vez com ZipOutputStream. O arquivo parcial só vira ZIP depois do fechamento. A limpeza não remove o vídeo original. |
| Processamento | Protege transições por métodos iniciar, concluir e falhar. Não depende de Spring nem do banco. |

**Limites atuais:** cinco minutos de execução do FFmpeg por padrão, configuráveis por FFMPEG_TIMEOUT; FFMPEG_BIN indica o executável. A extração detecta a imagem 3.601 e rejeita o trabalho em vez de entregar um ZIP truncado. São limites locais, não metas impostas pela FIAP. Este ambiente é para vídeos de teste confiáveis.

## Como reproduzir

### 1. Preparar e testar no PowerShell

Abra o Docker Desktop para a etapa MinIO. Na raiz do repositório, valide o JDK usado pelo Maven, não apenas o Java do terminal.

```powershell
cd C:\CODEX\processing-worker
.\mvnw.cmd -v
ffmpeg -version
.\mvnw.cmd verify "-DtestarFfmpeg=true"
```

Se o Maven indicar Java 17, ajuste JAVA_HOME para o JDK 21 na sessão e confira novamente. No IntelliJ, confira o SDK e o Maven Runner. O relatório fica em target/site/jacoco/index.html. Sem a opção de FFmpeg, os dois testes que exigem o executável são ignorados.

### 2. Testar sem infraestrutura

Na configuração Spring Boot da classe ProcessingWorkerApplication, deixe o perfil vazio. Sem argumentos, a saúde do processo pode ser consultada em http://localhost:8083/actuator/health. Isso não comprova conectividade com MinIO ou fila.

Para executar uma conversão e encerrar, use estes Program arguments, trocando o caminho pelo seu vídeo:

```text
--spring.main.web-application-type=none
--demo.video=C:\teste\teste.mp4
--demo.destino=C:\teste
--demo.zip=true
```

Sem o último argumento, o resultado é uma pasta com JPEGs. Com ele, o resultado é um ZIP novo. O modo local não usa a máquina de estados do fluxo MinIO.

### 3. Testar com MinIO real

1. Na raiz, rode `.\iniciar-minio.ps1`. O script cria o .env se necessário, aguarda a API e prepara os buckets. O Compose é do worker, não da infraestrutura central.
2. Abra http://127.0.0.1:19001 e faça login com os valores locais do .env. A API usa 19000. Não compartilhe o arquivo nem versione credenciais. A imagem legada da Bitnami e a conta administrativa são só para teste local.
3. Envie teste.mp4 ao bucket originais, sem subpasta. No IntelliJ, duplique a configuração, use a raiz do projeto como diretório de trabalho e informe apenas minio-local em Active profiles.
4. Substitua todos os argumentos anteriores por `--demo.origem=teste.mp4 --demo.saida=teste-02.zip`. Escolha uma saída inédita: uma chave repetida pode substituir outro ZIP.
5. Execute, confirme CONCLUIDO e baixe o arquivo em resultados. Abra o ZIP e compare a contagem com o console. Para testar rejeição antes do download, use teste.mp4 nos dois argumentos. O esperado é ERRO, PERMANENTE e exceção.
6. Para parar sem remover o volume, rode `docker compose -f compose.minio.yaml down`. Não use a opção de apagar volumes se quiser manter os arquivos.

Em outro ambiente, sem o perfil local, configurar MINIO_ENABLED, MINIO_ENDPOINT, MINIO_ACCESS_KEY, MINIO_SECRET_KEY, MINIO_BUCKET_INPUT e MINIO_BUCKET_OUTPUT. As chaves e endpoints definitivos dependem da equipe.

## Como interpretar os estados e erros

| Ocorrência | Resultado no código atual |
|---|---|
| Início e finalização normal | RECEBIDO → PROCESSANDO → CONCLUIDO. Falha de limpeza após upload confirmado gera aviso, não outro envio. |
| Chaves vazias ou iguais, zero frames ou limite excedido | PERMANENTE → ERRO. Repetir a entrada não corrige o problema. |
| Falha de socket antes do envio ou interrupção da extração | TRANSITORIA → AGUARDANDO_RETRY se houver saldo; caso contrário, ERRO. |
| Timeout de execução do FFmpeg ou código de saída não zero | TECNICA → ERRO. Não atribuir automaticamente a causa a um vídeo corrompido. |
| Exceção na fase de envio | ENVIO_INCERTO → INCERTO. Ainda não existe consulta automática para reconciliar o resultado. |

A demonstração cria um trabalho com limite de uma tentativa. No teste de recuperação, o próprio teste chama de novo o caso de uso com a mesma instância e limite dois. O código impede reiniciar uma instância concluída, mas um processo novo não conhece o histórico. Isso ainda não é idempotência distribuída.

## Evidências e limites dos testes

Na validação do PR #3, os 12 testes passaram com FFmpeg habilitado. A contagem é da execução registrada, não uma medição de cobertura.

| Suíte | Cenários exercitados |
|---|---|
| ProcessingWorkerApplicationTest (1) | Saúde HTTP sem infraestrutura externa. |
| ExtrairFramesTest (3) | Limpeza parcial, extração vazia, MP4 de dez segundos com JPEGs legíveis, comparação com ZIP e entrada inválida. |
| GerarZipDoVideoTest (2) | Ordem, conteúdo, execuções independentes e falha de compactação sem apagar o original. |
| ProcessarVideoArmazenadoTest (4) | Upload incerto, recuperação de download com um único envio, chaves iguais e SDK real contra HTTP simulado. |
| ProcessamentoTest (2) | Transições inválidas e esgotamento de tentativas. |

**Teste manual separado:** o MinIO real recebeu um ZIP de dez imagens no ensaio local. No teste de Gabriel pelo IntelliJ, o console registrou 20 imagens e o bucket resultados exibiu teste-01.zip com 2,3 MiB. Gabriel também validou o cenário de chaves iguais. Esses ensaios não comprovam processamento simultâneo nem entrega via RabbitMQ.

## O que falta para demonstrar o Hackathon

- Acordar o contrato, manter estados e tentativas no PostgreSQL e recuperar trabalhos interrompidos.
- Consumir e publicar via RabbitMQ, com confirmação, repetição limitada, filas de erro e tratamento de duplicatas.
- Resolver envio incerto, testar permissões mínimas, arquivos grandes e limites de recursos.
- Demonstrar duas réplicas com trabalhos sobrepostos, queda de uma delas, rastreamento e notificação sem duplicidade.
- Integrar com Video e Notification, validar isolamento por usuário e fornecer evidências ao grupo. A automação central e o schema precisam de alinhamento com Pedro.

**Para apresentar ao grupo:** “Separei a conversão do armazenamento. O worker já busca um vídeo no MinIO, extrai uma imagem por segundo e publica o ZIP. Testei a recuperação de uma falha de rede e a preservação do original. O próximo passo é fazer o pedido chegar pela fila e registrar o progresso de forma que outra réplica consiga continuar após uma queda.”
