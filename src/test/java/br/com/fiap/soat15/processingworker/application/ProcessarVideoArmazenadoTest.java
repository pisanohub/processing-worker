package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.adapter.out.*;
import br.com.fiap.soat15.processingworker.application.port.ArmazenamentoDeVideos;
import com.sun.net.httpserver.HttpServer;
import io.minio.MinioClient;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.*;

class ProcessarVideoArmazenadoTest {
    @Test
    void limpaTemporariosQuandoUploadFalha() {
        var local = new AtomicReference<Path>();
        var armazenamento = new ArmazenamentoDeVideos() {
            public void baixarVideo(String chave, Path destino) throws IOException {
                local.set(destino.getParent());
                Files.createFile(destino);
            }
            public void enviarZip(String chave, Path arquivo) throws IOException {
                assertThat(arquivo).isRegularFile();
                throw new IOException("upload falhou");
            }
        };
        var extracao = new ExtrairFrames((video, pasta) -> Files.createFile(pasta.resolve("001.jpg")));
        var caso = new ProcessarVideoArmazenado(armazenamento, new GerarZipDoVideo(extracao, new CompactadorZip()));
        assertThatThrownBy(() -> caso.executar("video.mp4", "saida.zip")).hasMessage("upload falhou");
        assertThat(local.get()).doesNotExist();
    }

    @Test
    @EnabledIfSystemProperty(named = "testarFfmpeg", matches = "true")
    void transfereVideoEZipComClienteMinioContraHttpSimulado(@TempDir Path pasta) throws Exception {
        var video = pasta.resolve("entrada.mp4");
        var gerador = new ProcessBuilder("ffmpeg", "-v", "error", "-f", "lavfi", "-i",
                "testsrc2=size=320x240:rate=25:duration=3", "-c:v", "mpeg4", video.toString()).inheritIO().start();
        assertThat(gerador.waitFor()).isZero();
        var recebido = new AtomicReference<byte[]>();
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/originais/teste.mp4", req -> {
            try (req) {
                req.getResponseHeaders().set("Content-Type", "video/mp4");
                req.sendResponseHeaders(200, Files.size(video));
                Files.copy(video, req.getResponseBody());
            }
        });
        servidor.createContext("/resultados/teste.zip", req -> {
            try (req) {
                if ("PUT".equals(req.getRequestMethod()) &&
                        "application/zip".equals(req.getRequestHeaders().getFirst("Content-Type"))) {
                    recebido.set(req.getRequestBody().readAllBytes());
                }
                req.getResponseHeaders().set("ETag", "teste");
                req.sendResponseHeaders(200, -1);
            }
        });
        servidor.start();
        try {
            var cliente = MinioClient.builder().endpoint("http://127.0.0.1:" + servidor.getAddress().getPort())
                    .region("us-east-1").credentials("teste", "teste-local").build();
            var armazenamento = new ArmazenamentoMinio(cliente, "originais", "resultados");
            var extracao = new ExtrairFrames(new ExtratorFfmpeg("ffmpeg", Duration.ofSeconds(30)));
            var caso = new ProcessarVideoArmazenado(armazenamento, new GerarZipDoVideo(extracao, new CompactadorZip()));
            assertThat(caso.executar("teste.mp4", "teste.zip").quantidade()).isEqualTo(3);
            try (var zip = new ZipInputStream(new ByteArrayInputStream(recebido.get()))) {
                for (int i = 1; i <= 3; i++) {
                    assertThat(zip.getNextEntry().getName()).isEqualTo("frame_00000" + i + ".jpg");
                    assertThat(ImageIO.read(zip).getWidth()).isEqualTo(320);
                }
                assertThat(zip.getNextEntry()).isNull();
            }
        } finally {
            servidor.stop(0);
        }
    }
}
