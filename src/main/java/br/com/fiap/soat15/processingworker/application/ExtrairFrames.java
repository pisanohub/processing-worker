package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.application.port.ExtratorDeFrames;
import br.com.fiap.soat15.processingworker.application.port.EntradaInvalidaException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public record ExtrairFrames(ExtratorDeFrames extrator) {
    // Em caso de sucesso, o chamador mantém os arquivos até terminar de usá-los.
    public List<Path> executar(Path video, Path destino) throws IOException, InterruptedException {
        if (!Files.isRegularFile(video) || !Files.isReadable(video)) {
            throw new IOException("Vídeo inexistente ou sem permissão de leitura");
        }
        Files.createDirectories(destino);
        Path pasta = Files.createTempDirectory(destino, "frames-");
        try {
            extrator.extrairUmPorSegundo(video.toAbsolutePath(), pasta);
            try (var arquivos = Files.list(pasta)) {
                var imagens = arquivos.filter(p -> p.toString().endsWith(".jpg")).sorted().toList();
                if (imagens.isEmpty()) {
                    throw new EntradaInvalidaException("Nenhuma imagem extraída do vídeo");
                }
                return imagens;
            }
        } catch (IOException | InterruptedException | RuntimeException erro) {
            try (var arquivos = Files.list(pasta)) {
                for (Path arquivo : arquivos.toList()) {
                    Files.deleteIfExists(arquivo);
                }
            } catch (IOException limpeza) {
                erro.addSuppressed(limpeza);
            }
            try {
                Files.deleteIfExists(pasta);
            } catch (IOException limpeza) {
                erro.addSuppressed(limpeza);
            }
            throw erro;
        }
    }
}
