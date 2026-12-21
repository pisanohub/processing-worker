# processing-worker

Worker de processamento de vídeos do FIAP X (Fase 5). Nesta etapa, o serviço
inicia e responde à verificação de saúde. Ainda não consome mensagens nem gera ZIP.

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

## Organização prevista

O consumidor RabbitMQ será o adaptador de entrada. O caso de uso de processamento
coordenará a extração de imagens e a geração do ZIP por interfaces de saída,
sem depender de classes do RabbitMQ ou do MinIO. Os adaptadores concretos
serão adicionados junto com as funcionalidades e seus testes.
O HTTP é reservado à saúde do processo, não ao recebimento dos vídeos.
