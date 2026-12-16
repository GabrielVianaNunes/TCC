package com.zeiss.pilot.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;

/**
 * Grava arquivos enviados sem confiar no nome que veio do navegador.
 */
public final class ArmazenamentoArquivos {

    private static final int TAMANHO_MAXIMO_NOME = 120;

    private ArmazenamentoArquivos() {}

    /** Só o nome (sem caminho), sem aspas nem caracteres de controle. */
    public static String nomeSeguro(String nomeOriginal) {
        String nome = nomeOriginal == null ? "" : nomeOriginal;
        nome = nome.substring(Math.max(nome.lastIndexOf('/'), nome.lastIndexOf('\\')) + 1);
        nome = nome.replaceAll("[^\\p{L}\\p{M}\\p{N}._ ()-]", "_").replaceFirst("^\\.+", "").strip();
        if (nome.length() > TAMANHO_MAXIMO_NOME) {
            nome = nome.substring(nome.length() - TAMANHO_MAXIMO_NOME); // preserva a extensão
        }
        return nome.isEmpty() ? "documento" : nome;
    }

    /** Grava na pasta com um prefixo único, para nomes repetidos não se sobrescreverem. */
    public static Path salvar(MultipartFile arquivo, Path pasta) throws IOException {
        Files.createDirectories(pasta);
        Path destino = pasta.resolve(UUID.randomUUID() + "_" + nomeSeguro(arquivo.getOriginalFilename()));
        try (InputStream conteudo = arquivo.getInputStream()) {
            Files.copy(conteudo, destino);
        }
        return destino;
    }
}
