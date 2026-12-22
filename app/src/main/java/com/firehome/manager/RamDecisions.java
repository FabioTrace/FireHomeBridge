package com.firehome.manager;

/** Process-local counts, no package history, logging or polling. */
final class RamDecisions {
    enum Reason {
        NORMAL("sem pressão"), RELIEVED("pressão cessou"), NO_TARGET("sem candidatos"),
        SMALL("abaixo do mínimo"), CHANGED("alvos mudaram"), LIMITED("intervalo de proteção"),
        USAGE("sem acesso ao uso"), UNAVAILABLE("leitura indisponível"), CANCELLED("interrompida"),
        SENT("lote enviado"), FAILED("falha no envio");

        final String label;
        Reason(String label) { this.label = label; }
    }

    private final int[] counts = new int[Reason.values().length];
    private Reason last;
    private String source;

    synchronized void record(String source, Reason reason) {
        counts[reason.ordinal()]++;
        this.source = source;
        last = reason;
    }

    synchronized String summary() {
        if (last == null) return "Aguardando avaliação";
        StringBuilder out = new StringBuilder(source).append(" · ").append(last.label);
        for (Reason reason : Reason.values()) {
            int count = counts[reason.ordinal()];
            if (count > 0) out.append(" · ").append(reason.label).append(' ').append(count);
        }
        return out.toString();
    }
}
