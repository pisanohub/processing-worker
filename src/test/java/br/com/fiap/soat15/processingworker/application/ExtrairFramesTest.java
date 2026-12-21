package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.adapter.out.ExtratorFfmpeg;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.*;

class ExtrairFramesTest {
    @TempDir Path pasta;

    @Test
    void removeApenasResultadoParcial() throws IOException {
        var video = Files.createFile(pasta.resolve("entrada.mp4"));
        var caso = new ExtrairFrames((origem, saida) -> {
            Files.createFile(saida.resolve("frame_000001.jpg"));
            throw new IOException("interrompido");
        });
        assertThatThrownBy(() -> caso.executar(video, pasta)).hasMessage("interrompido");
        try (var restantes = Files.list(pasta)) {
            assertThat(restantes.toList()).containsExactly(video);
        }
    }

    @Test
    void recusaResultadoVazio() throws IOException {
        var video = Files.createFile(pasta.resolve("entrada.mp4"));
        var caso = new ExtrairFrames((origem, saida) -> {});
        assertThatThrownBy(() -> caso.executar(video, pasta)).hasMessageContaining("Nenhuma imagem");
    }

    @Test
    @EnabledIfSystemProperty(named = "testarFfmpeg", matches = "true")
    void converteDezSegundosERecusaArquivoInvalido() throws Exception {
        var video = pasta.resolve("vídeo de teste.mp4");
        var gerador = new ProcessBuilder("ffmpeg", "-v", "error", "-f", "lavfi", "-i",
                "testsrc2=size=320x240:rate=25:duration=10", "-c:v", "mpeg4", video.toString())
                .inheritIO().start();
        assertThat(gerador.waitFor()).isZero();
        var caso = new ExtrairFrames(new ExtratorFfmpeg("ffmpeg", Duration.ofSeconds(30)));
        var frames = caso.executar(video, pasta);
        assertThat(frames).hasSize(10);
        for (Path frame : frames) {
            assertThat(ImageIO.read(frame.toFile()).getWidth()).isEqualTo(320);
        }
        var resultado = new GerarZipDoVideo(caso,
                new br.com.fiap.soat15.processingworker.adapter.out.CompactadorZip()).executar(video, pasta);
        try (var zip = new java.util.zip.ZipFile(resultado.arquivo().toFile())) {
            assertThat(zip.size()).isEqualTo(10);
            for (Path frame : frames) {
                try (var entrada = zip.getInputStream(zip.getEntry(frame.getFileName().toString()))) {
                    assertThat(entrada.readAllBytes()).isEqualTo(Files.readAllBytes(frame));
                }
            }
        }
        Files.writeString(video, "não é vídeo");
        assertThatThrownBy(() -> caso.executar(video, pasta)).hasMessageContaining("FFmpeg");
        assertThat(frames).allMatch(Files::exists);
    }
}
