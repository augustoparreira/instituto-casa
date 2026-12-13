package br.edu.unespar.trabalho.service;

import br.edu.unespar.trabalho.model.NivelAcesso;
import br.edu.unespar.trabalho.model.Operacao;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

import static br.edu.unespar.trabalho.model.Operacao.*;

/** Padrões, limites de concessão e dependências dos perfis. */
public final class PoliticaPermissoes {
    private static final EnumSet<Operacao> TECNICA = EnumSet.of(
            PAINEL_CONSULTAR, ADOLESCENTE_CONSULTAR, ADOLESCENTE_CADASTRAR, ADOLESCENTE_EDITAR,
            ADOLESCENTE_EXCLUIR, ADOLESCENTE_SITUACAO_ALTERAR, REFERENCIA_DEFINIR,
            FAMILIA_CONSULTAR, FAMILIA_ALTERAR, FAMILIA_REMOVER, FAMILIA_PESSOA_COMPARTILHADA_ALTERAR,
            SOCIAL_CONSULTAR, SOCIAL_ALTERAR, SAUDE_CONSULTAR, SAUDE_ALTERAR,
            EDUCACAO_CONSULTAR, EDUCACAO_ALTERAR, SIGILOSO_CONSULTAR, SIGILOSO_ALTERAR,
            MEDIDA_CONSULTAR, MEDIDA_CADASTRAR, MEDIDA_EDITAR, MEDIDA_ENCERRAR,
            FREQUENCIA_CONSULTAR, FREQUENCIA_REGISTRAR, FREQUENCIA_EDITAR, FREQUENCIA_EXCLUIR,
            HORAS_PSC_CONSULTAR, HORAS_PSC_REGISTRAR, FREQUENCIA_JUSTIFICATIVA_CONSULTAR,
            FREQUENCIA_JUSTIFICATIVA_ALTERAR, ATIVIDADE_GERENCIAR,
            AGENDA_CONSULTAR, AGENDA_CADASTRAR, AGENDA_EDITAR, AGENDA_EXCLUIR,
            PIA_CONSULTAR, PIA_ALTERAR, DOCUMENTO_CONSULTAR, DOCUMENTO_ALTERAR,
            RELATORIO_OPERACIONAL_GERAR, RELATORIO_CONSULTAR, RELATORIO_ALTERAR,
            RELATORIO_EXCLUIR, RELATORIO_EXPORTAR, SENHA_PROPRIA_ALTERAR,
            FREQUENCIA_MEDIDA_VINCULAR, ATIVIDADE_CADASTRAR);
    private static final EnumSet<Operacao> EDUCADOR = EnumSet.of(
            FREQUENCIA_CONSULTAR, FREQUENCIA_REGISTRAR, FREQUENCIA_EDITAR,
            FREQUENCIA_MEDIDA_VINCULAR, HORAS_PSC_CONSULTAR, HORAS_PSC_REGISTRAR, SENHA_PROPRIA_ALTERAR);
    private static final EnumSet<Operacao> EDUCADOR_OPCIONAIS = EnumSet.of(
            FREQUENCIA_EXCLUIR, ATIVIDADE_CADASTRAR, FREQUENCIA_JUSTIFICATIVA_CONSULTAR,
            FREQUENCIA_JUSTIFICATIVA_ALTERAR);

    private static final Map<Operacao, EnumSet<Operacao>> DEPENDENCIAS = Map.ofEntries(
            depende(PAINEL_CONSULTAR, ADOLESCENTE_CONSULTAR),
            depende(ADOLESCENTE_CADASTRAR, ADOLESCENTE_CONSULTAR),
            depende(ADOLESCENTE_EDITAR, ADOLESCENTE_CONSULTAR),
            depende(ADOLESCENTE_EXCLUIR, ADOLESCENTE_SITUACAO_ALTERAR),
            depende(ADOLESCENTE_SITUACAO_ALTERAR, ADOLESCENTE_EDITAR),
            depende(REFERENCIA_DEFINIR, ADOLESCENTE_EDITAR),
            depende(FAMILIA_ALTERAR, FAMILIA_CONSULTAR),
            depende(FAMILIA_REMOVER, FAMILIA_CONSULTAR),
            depende(FAMILIA_PESSOA_COMPARTILHADA_ALTERAR, FAMILIA_ALTERAR),
            depende(SOCIAL_ALTERAR, SOCIAL_CONSULTAR),
            depende(SAUDE_ALTERAR, SAUDE_CONSULTAR),
            depende(EDUCACAO_ALTERAR, EDUCACAO_CONSULTAR),
            depende(SIGILOSO_ALTERAR, SIGILOSO_CONSULTAR),
            depende(MEDIDA_CADASTRAR, MEDIDA_CONSULTAR),
            depende(MEDIDA_EDITAR, MEDIDA_CONSULTAR),
            depende(MEDIDA_ENCERRAR, MEDIDA_CONSULTAR),
            depende(FREQUENCIA_REGISTRAR, FREQUENCIA_CONSULTAR),
            depende(FREQUENCIA_EDITAR, FREQUENCIA_CONSULTAR),
            depende(FREQUENCIA_EXCLUIR, FREQUENCIA_CONSULTAR),
            depende(FREQUENCIA_MEDIDA_VINCULAR, FREQUENCIA_CONSULTAR),
            depende(HORAS_PSC_CONSULTAR, FREQUENCIA_CONSULTAR),
            depende(HORAS_PSC_REGISTRAR, HORAS_PSC_CONSULTAR, FREQUENCIA_MEDIDA_VINCULAR),
            depende(FREQUENCIA_JUSTIFICATIVA_CONSULTAR, FREQUENCIA_CONSULTAR),
            depende(FREQUENCIA_JUSTIFICATIVA_ALTERAR, FREQUENCIA_JUSTIFICATIVA_CONSULTAR, FREQUENCIA_EDITAR),
            depende(ATIVIDADE_CADASTRAR, FREQUENCIA_CONSULTAR),
            depende(ATIVIDADE_GERENCIAR, FREQUENCIA_CONSULTAR),
            depende(AGENDA_CADASTRAR, AGENDA_CONSULTAR, ADOLESCENTE_CONSULTAR),
            depende(AGENDA_EDITAR, AGENDA_CONSULTAR, ADOLESCENTE_CONSULTAR),
            depende(AGENDA_EXCLUIR, AGENDA_CONSULTAR),
            depende(PIA_ALTERAR, PIA_CONSULTAR),
            depende(DOCUMENTO_ALTERAR, DOCUMENTO_CONSULTAR),
            depende(RELATORIO_OPERACIONAL_GERAR, FREQUENCIA_CONSULTAR),
            depende(RELATORIO_CONSULTAR, ADOLESCENTE_CONSULTAR, FAMILIA_CONSULTAR,
                    SOCIAL_CONSULTAR, SAUDE_CONSULTAR, EDUCACAO_CONSULTAR, SIGILOSO_CONSULTAR,
                    MEDIDA_CONSULTAR, FREQUENCIA_CONSULTAR, FREQUENCIA_JUSTIFICATIVA_CONSULTAR,
                    HORAS_PSC_CONSULTAR, AGENDA_CONSULTAR, PIA_CONSULTAR, DOCUMENTO_CONSULTAR),
            depende(RELATORIO_ALTERAR, RELATORIO_CONSULTAR),
            depende(RELATORIO_EXCLUIR, RELATORIO_CONSULTAR),
            depende(RELATORIO_EXPORTAR, RELATORIO_CONSULTAR));

    private PoliticaPermissoes() { }

    private static Map.Entry<Operacao, EnumSet<Operacao>> depende(Operacao operacao, Operacao primeira, Operacao... demais) {
        return Map.entry(operacao, EnumSet.of(primeira, demais));
    }

    public static EnumSet<Operacao> padrao(NivelAcesso perfil) {
        return switch (perfil) {
            case ADMINISTRADOR -> EnumSet.allOf(Operacao.class);
            case EQUIPE_TECNICA -> TECNICA.clone();
            case EDUCADOR -> EDUCADOR.clone();
        };
    }

    public static boolean obrigatoria(NivelAcesso perfil, Operacao operacao) {
        return perfil == NivelAcesso.ADMINISTRADOR || operacao == SENHA_PROPRIA_ALTERAR;
    }

    public static boolean personalizavel(NivelAcesso perfil, Operacao operacao) {
        return !obrigatoria(perfil, operacao) && (padrao(perfil).contains(operacao)
                || perfil == NivelAcesso.EDUCADOR && EDUCADOR_OPCIONAIS.contains(operacao));
    }

    public static EnumSet<Operacao> efetivas(NivelAcesso perfil, Map<Operacao, Boolean> excecoes) {
        var efetivas = selecionar(perfil, excecoes);
        while (efetivas.removeIf(operacao -> !dependenciasSatisfeitas(operacao, efetivas))) {
            // Uma dependência removida pode tornar outra operação indisponível.
        }
        return efetivas;
    }

    public static Map<Operacao, Boolean> validarPersonalizacao(NivelAcesso perfil, Map<Operacao, Boolean> solicitadas) {
        var normalizadas = new EnumMap<Operacao, Boolean>(Operacao.class);
        var padrao = padrao(perfil);
        solicitadas.forEach((operacao, valor) -> {
            if (!personalizavel(perfil, operacao) || valor == null) throw new AcessoNegadoException();
            if (valor != padrao.contains(operacao)) normalizadas.put(operacao, valor);
        });
        var escolhidas = selecionar(perfil, normalizadas);
        for (var operacao : escolhidas) {
            if (!dependenciasSatisfeitas(operacao, escolhidas)) {
                throw new IllegalArgumentException("Para habilitar " + operacao.name() + ", habilite também "
                        + DEPENDENCIAS.get(operacao).stream().filter(dep -> !escolhidas.contains(dep)).toList() + ".");
            }
        }
        return Map.copyOf(normalizadas);
    }

    private static EnumSet<Operacao> selecionar(NivelAcesso perfil, Map<Operacao, Boolean> excecoes) {
        var escolhidas = padrao(perfil);
        excecoes.forEach((operacao, habilitada) -> {
            if (personalizavel(perfil, operacao)) {
                if (Boolean.TRUE.equals(habilitada)) escolhidas.add(operacao);
                else escolhidas.remove(operacao);
            }
        });
        return escolhidas;
    }

    private static boolean dependenciasSatisfeitas(Operacao operacao, EnumSet<Operacao> escolhidas) {
        var necessarias = DEPENDENCIAS.get(operacao);
        return necessarias == null || escolhidas.containsAll(necessarias);
    }
}
