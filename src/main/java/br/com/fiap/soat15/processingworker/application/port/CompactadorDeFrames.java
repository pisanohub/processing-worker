package br.com.fiap.soat15.processingworker.application.port;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public interface CompactadorDeFrames {
    void compactar(List<Path> imagens, Path arquivo) throws IOException;
}
