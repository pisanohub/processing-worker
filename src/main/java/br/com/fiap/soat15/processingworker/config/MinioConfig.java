package br.com.fiap.soat15.processingworker.config;

import br.com.fiap.soat15.processingworker.adapter.out.ArmazenamentoMinio;
import br.com.fiap.soat15.processingworker.application.GerarZipDoVideo;
import br.com.fiap.soat15.processingworker.application.ProcessarVideoArmazenado;
import br.com.fiap.soat15.processingworker.domain.Processamento;
import br.com.fiap.soat15.processingworker.application.port.ArmazenamentoDeVideos;
import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "minio.enabled", havingValue = "true")
class MinioConfig {
    @Bean
    ArmazenamentoDeVideos armazenamento(@Value("${minio.endpoint}") String endpoint,
            @Value("${minio.access.key}") String acesso, @Value("${minio.secret.key}") String segredo,
            @Value("${minio.bucket.input}") String entrada, @Value("${minio.bucket.output}") String saida) {
        var cliente = MinioClient.builder().endpoint(endpoint).credentials(acesso, segredo).build();
        return new ArmazenamentoMinio(cliente, entrada, saida);
    }

    @Bean
    ProcessarVideoArmazenado processamento(ArmazenamentoDeVideos armazenamento, GerarZipDoVideo gerador) {
        return new ProcessarVideoArmazenado(armazenamento, gerador);
    }

    @Bean
    @ConditionalOnProperty(name = "demo.origem")
    ApplicationRunner demoMinio(ProcessarVideoArmazenado caso, @Value("${demo.origem}") String origem,
                                @Value("${demo.saida}") String saida) {
        return args -> {
            var trabalho = new Processamento(1);
            try {
                var resultado = caso.executar(origem, saida, trabalho);
                System.out.printf("%d imagens enviadas em %s%n", resultado.quantidade(), resultado.chaveZip());
            } finally {
                System.out.printf("Estado: %s | Tentativas: %d | Falha: %s%n", trabalho.estado(),
                        trabalho.tentativas(), trabalho.falha() == null ? "nenhuma" : trabalho.falha());
            }
        };
    }
}
