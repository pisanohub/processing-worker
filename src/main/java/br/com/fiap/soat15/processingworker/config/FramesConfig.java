package br.com.fiap.soat15.processingworker.config;

import br.com.fiap.soat15.processingworker.adapter.out.ExtratorFfmpeg;
import br.com.fiap.soat15.processingworker.application.ExtrairFrames;
import br.com.fiap.soat15.processingworker.application.port.ExtratorDeFrames;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class FramesConfig {
    @Bean
    ExtratorDeFrames extrator(@Value("${ffmpeg.bin:ffmpeg}") String bin,
                              @Value("${ffmpeg.timeout:5m}") Duration timeout) {
        return new ExtratorFfmpeg(bin, timeout);
    }

    @Bean
    ExtrairFrames extrairFrames(ExtratorDeFrames extrator) {
        return new ExtrairFrames(extrator);
    }

    @Bean
    @ConditionalOnProperty(name = "demo.video")
    ApplicationRunner demo(ExtrairFrames caso, @Value("${demo.video}") Path video,
                            @Value("${demo.destino:target/demo}") Path destino) {
        return args -> {
            var frames = caso.executar(video, destino);
            System.out.printf("%d imagens em %s%n", frames.size(), frames.getFirst().toAbsolutePath().getParent());
        };
    }
}
