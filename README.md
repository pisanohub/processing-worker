# processing-worker

Worker de processamento de vídeos do FIAP X (Fase 5). Extrai imagens JPEG
localmente e pode reuni-las em ZIP. Ainda não consome mensagens.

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
