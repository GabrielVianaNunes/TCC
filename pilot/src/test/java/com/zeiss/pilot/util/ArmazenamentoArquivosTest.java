package com.zeiss.pilot.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class ArmazenamentoArquivosTest {

    @TempDir
    Path base;

    private MockMultipartFile arquivo(String nome, String conteudo) {
        return new MockMultipartFile("arquivo", nome, "application/pdf", conteudo.getBytes());
    }

    @Test
    void nomeComCaminhoNaoSaiDaPasta() throws IOException {
        Path pasta = base.resolve("Usuario1");
        for (String nome : new String[] { "../../fora.pdf", "..\\..\\fora.pdf", "/etc/fora.pdf", "C:\\x\\fora.pdf" }) {
            Path salvo = ArmazenamentoArquivos.salvar(arquivo(nome, "a"), pasta);

            assertEquals(pasta, salvo.getParent(), nome);
        }
    }

    @Test
    void arquivosComMesmoNomeNaoSeSobrescrevem() throws IOException {
        Path primeiro = ArmazenamentoArquivos.salvar(arquivo("laudo.pdf", "um"), base);
        Path segundo = ArmazenamentoArquivos.salvar(arquivo("laudo.pdf", "dois"), base);

        assertNotEquals(primeiro, segundo);
        assertEquals("um", Files.readString(primeiro));
    }

    @Test
    void nomeSeguroMantemAcentosERemoveAspasECaminho() {
        assertEquals("Certificação NR-10 (2026).pdf",
                ArmazenamentoArquivos.nomeSeguro("Certificação NR-10 (2026).pdf"));
        assertEquals("a_b_.pdf", ArmazenamentoArquivos.nomeSeguro("../a\"b\n.pdf"));
        assertEquals("documento", ArmazenamentoArquivos.nomeSeguro(".."));
    }
}
