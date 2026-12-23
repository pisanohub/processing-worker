# processing-worker

- [Guia do worker: implementação, execução e testes](docs/guia-processing-worker.md)
- [Proposta de contrato entre Video, Worker e Notification (em revisão)](docs/contrato-integracao.md)

Worker de processamento de vídeos do FIAP X (Fase 5). Extrai imagens JPEG
localmente e pode reuni-las em ZIP. Ainda não consome mensagens.

## Estados internos do processamento com armazenamento

Cada trabalho começa em RECEBIDO. Somente RECEBIDO ou AGUARDANDO_RETRY
podem entrar em PROCESSANDO. Após confirmação do envio, passa a CONCLUIDO.

| Situação | Decisão local |
| --- | --- |
| Chaves inválidas, nenhum frame ou limite de frames excedido | PERMANENTE → ERRO |
| Falha de socket no download ou interrupção da extração | TRANSITORIA → AGUARDANDO_RETRY se houver saldo, senão ERRO |
| Falha técnica não identificada antes do envio, inclusive saída não zero do FFmpeg | TECNICA → ERRO; investigar sem atribuir culpa ao usuário |
| Exceção durante o envio | ENVIO_INCERTO → INCERTO; conferir objeto antes de repetir |

O limite inclui a primeira tentativa. O modo demo executa uma única tentativa
e imprime o estado final no console. Para testar uma falha sem alterar arquivos,
informe a mesma chave em --demo.origem e --demo.saida.

Essas regras são locais e provisórias. O chamador deve reutilizar a mesma
instância de Processamento para repetir o mesmo trabalho. Não há agendador,
persistência, reconciliação, proteção entre réplicas ou contrato de fila ainda.

## MinIO local no IntelliJ (Windows)

Com Docker Desktop aberto, rode `.\iniciar-minio.ps1` no PowerShell na raiz do
projeto. O script cria um arquivo .env privado se ele não existir, aguarda a
API e prepara os buckets. Use apenas vídeos de teste: esta imagem legada da
Bitnami e a conta administrativa são exclusivas do ambiente local.

1. Abra http://127.0.0.1:19001 e use os valores de MINIO_ROOT_USER e
   MINIO_ROOT_PASSWORD do .env. Não compartilhe esse arquivo.
2. Em originais, envie teste.mp4 sem subpasta.
3. Duplique a configuração Spring Boot do worker (JDK 21, ffmpeg no PATH).
   Use a raiz do projeto como Working directory, Active profiles: minio-local.
   Remova variáveis MINIO_* antigas e substitua os Program arguments por
   `--demo.origem=teste.mp4 --demo.saida=teste-01.zip`.
4. Execute e baixe teste-01.zip em resultados. Use outro nome ao repetir
   para não substituir um resultado anterior. O upload sozinho não inicia o worker.

A API fica em 127.0.0.1:19000. Para parar, rode
`docker compose -f compose.minio.yaml down` sem -v para preservar o volume.
Para reiniciar, repita o script. O Compose é independente do fiapx-infra.

## Processar objetos em outro servidor MinIO (sem o perfil minio-local)

Por padrão o worker não precisa de MinIO. Para a demonstração, use um
servidor de teste com buckets já criados e vídeo de confiança. No IntelliJ,
configure em Environment variables (exemplos locais, não são contratos da equipe):

- `MINIO_ENABLED=true`
- `MINIO_ENDPOINT=http://127.0.0.1:9000` (API, não o console)
- `MINIO_BUCKET_INPUT=originais` e `MINIO_BUCKET_OUTPUT=resultados`
- `MINIO_ACCESS_KEY` e `MINIO_SECRET_KEY` da conta de teste, sem versionar.

Suba o vídeo em `originais/teste.mp4`. Substitua os argumentos da demonstração
local pelos seguintes em Program arguments:

```text
--spring.main.web-application-type=none --demo.origem=teste.mp4 --demo.saida=teste-01.zip
```

Abra `resultados/teste-01.zip` no console do MinIO e confira as imagens.
Escolha uma chave nova para cada teste: o envio pode substituir um objeto existente.
Somente os temporários locais da tarefa são removidos. Para voltar ao modo
local, retire as variáveis e os argumentos do MinIO.

O teste com `-DtestarFfmpeg=true` usa o cliente MinIO e FFmpeg reais com
GET/PUT HTTP simulados. Ele não valida autenticação, descoberta da região,
permissões, transferências multipart ou disponibilidade do servidor real.

## Gerar ZIP localmente

Com Java 21 e FFmpeg no PATH, abra o PowerShell na raiz do projeto:

```powershell
.\mvnw.cmd verify "-DtestarFfmpeg=true"
java -jar target/processing-worker-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none "--demo.video=C:\Videos\meu video.mp4" "--demo.destino=C:\teste" --demo.zip=true
```

No IntelliJ, use os mesmos argumentos a partir de `--spring.main`.
Cada execução cria um novo `frames-<identificador>.zip` no destino.
GerarZipDoVideo usa CompactadorZip para copiar as imagens em ordem,
sem incluir caminhos locais. Ao terminar ou falhar, o worker limpa os
temporários dessa execução. Sem `--demo.zip=true`, mantém os JPEGs soltos.

## Extrair imagens no PowerShell

Com o JDK 21 ativo e ffmpeg no PATH, execute na raiz do projeto:

```powershell
.\mvnw.cmd verify "-DtestarFfmpeg=true"
java -jar target/processing-worker-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none "--demo.video=C:\Videos\meu video.mp4"
```

Substitua o caminho por um MP4 local de confiança. A demonstração termina
após extrair uma imagem por segundo em uma nova pasta dentro de `target/demo`.
O Maven clean apaga target; use `--demo.destino=C:\Imagens` para guardar fora.
O vídeo original não é alterado. Não use este modo para uploads públicos.

Limites provisórios: 3600 imagens e 5 minutos de execução (`FFMPEG_TIMEOUT`).
Configure `FFMPEG_BIN` para usar outro executável na aplicação. O teste real
usa ffmpeg do PATH e é opcional para ambientes sem a ferramenta.

## Executar localmente

Use JDK 21. O Maven Wrapper baixa o Maven no primeiro uso. Não é necessário
subir Docker, banco, fila ou armazenamento para validar esta etapa.

No PowerShell, confira se o Maven mostra Java 21. Se necessário, ajuste
`$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.10'` para o JDK instalado.

```powershell
.\mvnw.cmd -v
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

No Linux/macOS, use `./mvnw` no lugar de `.\mvnw.cmd`.
Com a aplicação em execução, consulte http://localhost:8083/actuator/health.
O resultado esperado é HTTP 200 com `{"status":"UP"}`. A porta local pode
ser alterada com `SERVER_PORT`. O teste usa uma porta aleatória.

Relatório de cobertura: `target/site/jacoco/index.html` após `verify`.

## Organização

ExtrairFrames cria uma pasta por execução e remove resultados parciais.
Ele depende da interface ExtratorDeFrames. O adaptador ExtratorFfmpeg
executa o processo externo. FramesConfig conecta essas peças no Spring.
O consumidor RabbitMQ será um futuro adaptador de entrada.
O HTTP é reservado à saúde do processo, não ao recebimento dos vídeos.
