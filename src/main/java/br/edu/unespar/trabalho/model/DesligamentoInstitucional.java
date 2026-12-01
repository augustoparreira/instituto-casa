package br.edu.unespar.trabalho.model;

import java.time.LocalDate;
import java.time.ZoneId;

/** Período de desligamento comprovado e sua versão para edição administrativa. */
public record DesligamentoInstitucional(long id, long cpfAdolescente, LocalDate dataDesligamento,
                                        LocalDate dataRetorno, long versao) {
    private static final ZoneId FUSO_INSTITUICAO = ZoneId.of("America/Sao_Paulo");

    public static LocalDate hoje() {
        return LocalDate.now(FUSO_INSTITUICAO);
    }

    public boolean vigente() {
        return dataRetorno == null;
    }

    public LocalDate dataRevisao() {
        return dataDesligamento.plusYears(5);
    }

    public boolean requerRevisao(LocalDate referencia) {
        return vigente() && !dataRevisao().isAfter(referencia);
    }
}
