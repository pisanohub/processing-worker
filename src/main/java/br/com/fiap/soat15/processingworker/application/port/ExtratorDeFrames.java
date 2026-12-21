package br.com.fiap.soat15.processingworker.application.port;

import java.io.IOException;
import java.nio.file.Path;

public interface ExtratorDeFrames {
    void extrairUmPorSegundo(Path video, Path diretorio) throws IOException, InterruptedException;
}
