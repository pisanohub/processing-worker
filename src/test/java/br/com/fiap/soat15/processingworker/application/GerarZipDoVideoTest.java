package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.adapter.out.CompactadorZip;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.*;

class GerarZipDoVideoTest {
    @TempDir Path pasta;
    private final ExtrairFrames extracao = new ExtrairFrames((video, destino) -> {
        Files.writeString(destino.resolve("002.jpg"), "segundo");
        Files.writeString(destino.resolve("001.jpg"), "primeiro");
    });

    @Test
    void preservaConteudoOrdemEExecucoesAnteriores() throws Exception {
        var video = Files.writeString(pasta.resolve("video.mp4"), "original");
        var caso = new GerarZipDoVideo(extracao, new CompactadorZip());
        var primeiro = caso.executar(video, pasta);
        var segundo = caso.executar(video, pasta);
        assertThat(primeiro.quantidade()).isEqualTo(2);
        try (var arquivos = Files.list(pasta)) {
            assertThat(arquivos.toList()).containsExactlyInAnyOrder(video, primeiro.arquivo(), segundo.arquivo());
        }
        try (var zip = new ZipFile(primeiro.arquivo().toFile())) {
            assertThat(zip.stream().map(e -> e.getName()).toList()).containsExactly("001.jpg", "002.jpg");
            assertThat(zip.getInputStream(zip.getEntry("001.jpg")).readAllBytes()).isEqualTo("primeiro".getBytes());
            assertThat(zip.getInputStream(zip.getEntry("002.jpg")).readAllBytes()).isEqualTo("segundo".getBytes());
        }
    }

    @Test
    void removeZipParcialSemApagarVideo() throws IOException {
        var video = Files.writeString(pasta.resolve("video.mp4"), "original");
        var caso = new GerarZipDoVideo(extracao, (imagens, arquivo) -> {
            Files.writeString(arquivo, "parcial");
            throw new IOException("disco cheio");
        });
        assertThatThrownBy(() -> caso.executar(video, pasta)).hasMessage("disco cheio");
        try (var arquivos = Files.list(pasta)) {
            assertThat(arquivos.toList()).containsExactly(video);
        }
        assertThat(Files.readString(video)).isEqualTo("original");
    }
}
