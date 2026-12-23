package br.com.fiap.soat15.processingworker.adapter.out;

import br.com.fiap.soat15.processingworker.application.port.ExtratorDeFrames;
import br.com.fiap.soat15.processingworker.application.port.EntradaInvalidaException;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

public record ExtratorFfmpeg(String executavel, Duration timeout) implements ExtratorDeFrames {
    @Override
    public void extrairUmPorSegundo(Path video, Path diretorio) throws IOException, InterruptedException {
        var processo = new ProcessBuilder(executavel, "-nostdin", "-n", "-xerror",
                "-protocol_whitelist", "file", "-format_whitelist", "mov,matroska,avi,mpeg,mpegts",
                "-i", video.toString(), "-map", "0:V:0", "-vf", "fps=1", "-q:v", "2",
                "-frames:v", "3601", "frame_%06d.jpg")
                .directory(diretorio.toFile())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            if (!processo.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IOException("Tempo limite de extração excedido");
            }
            if (processo.exitValue() != 0) {
                throw new IOException("FFmpeg não conseguiu extrair os frames (código " + processo.exitValue() + ")");
            }
            if (java.nio.file.Files.exists(diretorio.resolve("frame_003601.jpg"))) {
                throw new EntradaInvalidaException("Limite local de 3600 imagens excedido");
            }
        } finally {
            if (processo.isAlive()) {
                processo.destroyForcibly().waitFor();
            }
        }
    }
}
