# FIAP X: contrato de integração do processamento

**Proposta v1 para revisão da equipe. Gabriel Ramos, Processing Worker.** Os exemplos são fictícios. As filas ainda não estão implementadas no worker. A proposta parte do desenho do Pedro (Proposta Fase 5, pp. 2–5) e das regras locais do PR #3. Não é uma especificação oficial da FIAP.

## O que precisamos aprovar

| Quem revisa | Decisão proposta |
|---|---|
| Gabriel Souza (Video) | Gerar videoId e jobId, registrar o dono e a chave do original, publicar o comando e autorizar a consulta e o download. |
| Gabriel Ramos (Worker) | Consumir o comando, controlar as tentativas, gerar o ZIP, registrar o resultado e publicar o evento final. |
| Guilherme (Notification) | Resolver o destinatário, evitar avisos repetidos, enviar e-mail e monitorar falhas de entrega. |
| Pedro (Infra) | Validar o schema, acessos, volumes, buckets, versão do broker e configuração compatível das filas. |

**Exemplo:** um vídeo de 20 segundos chega ao Video. O Video guarda o MP4 no MinIO e aceita o pedido sem esperar a conversão. O Worker recebe identificadores, baixa o original, gera o ZIP e registra o resultado. O Notification avisa o usuário. O download passa pelo Video, que confere se o vídeo pertence ao usuário autenticado. Falha no e-mail não desfaz o ZIP.

## 1. Comando: Video → Worker

Fila **video.processar**. Uma mensagem pede uma operação. JSON UTF-8, content-type application/json. Todos os campos do exemplo são obrigatórios.

```json
{
  "schemaVersion": 1,
  "type": "ProcessarVideo",
  "messageId": "303c8a60-bfe1-446b-a521-6e5e8426c852",
  "jobId": "20ab66dc-920b-4238-a507-269205df1a83",
  "videoId": "42",
  "occurredAt": "2026-12-22T13:00:00Z"
}
```

| Campo | Regra e motivo |
|---|---|
| schemaVersion | Inteiro. Na v1, aceitar campos extras opcionais. Mudança incompatível exige nova versão. |
| type | Texto exato. Distingue uma solicitação de um resultado. |
| messageId | UUID da mensagem lógica. Preservar ao reenviar a mesma mensagem. Cada evento novo recebe outro UUID. |
| jobId | UUID da execução de negócio. Une logs, comando e resultado. Mantê-lo nas tentativas. Só um reprocessamento solicitado explicitamente cria outro jobId. |
| videoId | Identificador do vídeo como texto não vazio. O exemplo usa “42”; alinhar o tipo do banco com Pedro. Não substitui autorização. |
| occurredAt | Instante UTC em ISO 8601. Não usar o relógio para deduplicar nem decidir qual trabalho é o atual. |

**Por que não enviar o MP4 ou o e-mail?** O Worker consulta o registro pelo par videoId e jobId e usa a chave salva pelo Video. Isso reduz o tamanho da mensagem e evita aceitar caminhos arbitrários. Exige acesso de leitura aos metadados. Se preferirem enviar a chave, revisem o contrato antes da implementação.

## 2. Evento: Worker → Notification

Fila **video.notificar**. Um evento registra um fato já confirmado. O Worker publica um único resultado lógico por jobId; a entrega física pode ocorrer mais de uma vez.

### Sucesso

```json
{
  "schemaVersion": 1,
  "type": "ProcessamentoConcluido",
  "messageId": "71add093-0a72-49ff-a374-aad00ce1896f",
  "causationId": "303c8a60-bfe1-446b-a521-6e5e8426c852",
  "jobId": "20ab66dc-920b-4238-a507-269205df1a83",
  "videoId": "42",
  "occurredAt": "2026-12-22T13:00:24Z",
  "status": "CONCLUIDO",
  "frameCount": 20
}
```

### Falha definitiva (alternativa ao sucesso, nunca os dois)

```json
{
  "schemaVersion": 1,
  "type": "ProcessamentoFalhou",
  "messageId": "65ad8770-1c52-4ea2-bec0-b571a7466634",
  "causationId": "303c8a60-bfe1-446b-a521-6e5e8426c852",
  "jobId": "20ab66dc-920b-4238-a507-269205df1a83",
  "videoId": "42",
  "occurredAt": "2026-12-22T13:00:05Z",
  "status": "ERRO",
  "errorCode": "SEM_FRAMES"
}
```

Os campos comuns e causationId são obrigatórios. causationId aponta para o messageId do comando original. Sucesso exige frameCount inteiro positivo e omite errorCode. Erro exige errorCode e omite frameCount. Rejeitar combinações inconsistentes. Códigos iniciais: SEM_FRAMES, LIMITE_FRAMES, FALHA_TECNICA e TENTATIVAS_ESGOTADAS. O Notification traduz o código para uma orientação; não enviar stack trace, JWT, senha ou URL pública.

**Destinatário a aprovar:** Guilherme consultaria uma visão de leitura restrita por videoId e jobId com apenas o destinatário necessário, sem acesso à tabela completa de usuários. Isso evita replicar e-mail na fila, mas cria dependência do banco compartilhado. Se a equipe preferir uma API interna, definir responsável e comportamento em indisponibilidade.

## 3. Dados e estados compartilhados

Proposta: buckets privados configuráveis, localmente originais e resultados. Exemplo de chave original: videos/42/original.mp4. Resultado: jobs/{jobId}/frames.zip. O Video guarda a chave de entrada e o dono. O Worker não altera esses campos. Gravar a chave final e a contagem só após confirmação do upload. Não reutilizar os nomes fixos da demonstração entre usuários.

| Estado interno | O que o Video exibe | Próxima ação |
|---|---|---|
| RECEBIDO | Recebido | Video registrou o trabalho e a intenção de publicar. |
| PROCESSANDO | Processando | Uma réplica adquiriu o trabalho. |
| AGUARDANDO_RETRY | Aguardando nova tentativa | Repetir após atraso, preservando jobId. |
| INCERTO | Verificando envio | Conferir o objeto. Sem aviso final ou reenvio cego. |
| CONCLUIDO | Disponível para download | Autorizar acesso pelo dono. |
| ERRO | Falha | Exibir orientação segura e avisar o destinatário. |

Para reduzir mudanças no schema, o Video pode mapear os dois estados intermediários adicionais para “Processando” na interface. O banco precisa preservar a distinção operacional. Usar PostgreSQL como fonte de verdade e cache por usuário com expiração curta. O Worker não escreve no Redis.

## 4. Entrega, repetição e recuperação

1. **Aceite:** guardar o MP4 e, numa transação, registrar o trabalho e a intenção de publicação (outbox). Só então devolver 202 com videoId. Se a gravação no banco falhar, não confirmar aceite; limpar objetos órfãos depois. Um publicador deve verificar roteamento e confirmação do broker antes de marcar a publicação como enviada.
2. **Concorrência:** fila durável, mensagens persistentes, ACK manual e inicialmente uma tarefa pendente por consumidor. Adquirir o job por atualização condicional no banco. Usar prazo de posse renovável e versão da tentativa para recuperar quedas sem aceitar o resultado de uma réplica antiga. Não manter transação aberta durante FFmpeg.
3. **Conclusão:** salvar estado final e evento de saída na mesma transação. ACK significa que o broker pode remover a entrega. Só confirmar após persistir o desfecho ou a próxima ação recuperável. Em duplicata de trabalho finalizado, não gerar outro ZIP. Deduplicar o aviso por jobId e tipo; tratar separadamente o caso de queda após o provedor aceitar o e-mail.
4. **Tentativas:** proposta de três execuções totais, com esperas de 10 s e 60 s. Usar agendamento persistido ou filas de atraso, não reenvio imediato infinito. Contador no banco, não no payload. Uma interrupção de rede antes do envio admite nova tentativa. Entrada sem frames ou acima do limite encerra sem repetição. Código de saída genérico do FFmpeg não prova vídeo corrompido.
5. **Envio incerto:** guardar tamanho e checksum esperado antes do upload. Conferir objeto e metadados do job. Se íntegro, concluir; se comprovadamente ausente, autorizar nova tentativa dentro do limite. Se divergente ou ainda sem confirmação, manter INCERTO e alertar para revisão. Essas transições ainda não existem no código.
6. **Filas de erro:** video.processar.dlq e video.notificar.dlq são nomes propostos. Comando inválido ou versão desconhecida vai para quarentena sem executar FFmpeg. No esgotamento com job identificado, registrar ERRO e evento único. Sem identificação confiável, alertar a equipe, sem presumir destinatário.

**Diferença em relação ao desenho do Pedro:** sugerimos que o Worker trate a DLQ de processamento e recupere o estado antes de emitir o aviso normal. Isso evita que o Notification envie e-mail enquanto o vídeo continua preso ou que duas fontes gerem avisos. Exige um consumidor de recuperação no Worker e alerta se ele estiver indisponível. Se mantivermos o Notification na DLQ, definir quem fecha o estado e como deduplicar. A DLQ de e-mail fica para inspeção e reenvio controlado, sem reprocessar vídeos.

## 5. Como saber se a integração está pronta

| Teste conjunto | Evidência esperada |
|---|---|
| Dois uploads e duas réplicas | Intervalos de processamento sobrepostos, dois ZIPs corretos e nenhum acesso cruzado. |
| Comando duplicado e queda antes do ACK | Mesmo job, um resultado válido, sem nova notificação lógica. |
| Broker fora do ar após aceite | Trabalho recuperado e publicado quando o broker voltar. |
| Falha no download e timeout no upload | Primeiro caso respeita o limite; segundo verifica o objeto antes de repetir. |
| Mensagem inválida ou falha de e-mail | Quarentena observável, sem loop e sem apagar o ZIP. |

**Para fechar a v1:** confirmar IDs e chaves com Souza; acesso ao destinatário e eventos com Guilherme; schema, política de tentativas e dono da DLQ com Pedro. Depois, colocar estes exemplos em testes de contrato nos dois lados. Até lá, não tratar a proposta como comportamento em produção.
