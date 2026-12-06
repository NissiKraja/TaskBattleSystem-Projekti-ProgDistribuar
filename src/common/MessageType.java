package common;

/** Llojet e mesazheve qe kalojne permes Gateway-t. */
public enum MessageType {
    REGISTER,     // sherbimi/lojtari regjistrohet te Gateway (sender = emri, text = roli)
    REGISTERED,   // Gateway konfirmon regjistrimin
    TASK,         // nje detyre e re (Task Service -> Gateway -> Solvers)
    ANSWER,       // pergjigja e lojtarit (Solver -> Gateway -> Score Service)
    RESULT,       // rezultati i kontrollit (Gateway -> Solver)
    ROUND_END,    // raundi mbaroi (Task Service -> Gateway -> te gjithe)
    SCOREBOARD,   // tabela e pikeve (Gateway -> te gjithe)
    GAME_START,   // loja filloi
    GAME_OVER,    // loja mbaroi, shpallet fituesi
    INFO,         // mesazh informues
    ERROR         // mesazh gabimi
}
