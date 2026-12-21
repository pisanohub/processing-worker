package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.application.port.CompactadorDeFrames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public record GerarZipDoVideo(ExtrairFrames extracao, CompactadorDeFrames compactador) {
    public record Resultado(Path arquivo, int quantidade) {}

    public Resultado executar(Path video, Path destino) throws IOException, InterruptedException {
        var imagens = extracao.executar(video, destino);
        Path pasta = imagens.getFirst().getParent();
        Path parcial = pasta.resolve("resultado.part");
        Path resultado = pasta.resolveSibling(pasta.getFileName() + ".zip");
        // Só disponibiliza o ZIP depois de fechar todas as entradas.
        try (var temporarios = new Temporarios(pasta)) {
            compactador.compactar(imagens, parcial);
            Files.move(parcial, resultado);
            return new Resultado(resultado, imagens.size());
        }
    }

    private record Temporarios(Path pasta) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            try (var arquivos = Files.list(pasta)) {
                for (Path arquivo : arquivos.toList()) {
                    Files.deleteIfExists(arquivo);
                }
            }
            Files.deleteIfExists(pasta);
        }
    }
}
