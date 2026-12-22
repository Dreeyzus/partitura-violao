package com.partitura.violao

/**
 * Complete 8-level pedagogy (Zero -> Classical -> Choro/Baixarias -> Jazz Improvisation),
 * 10 transposable Choro Baixaria formulas, and 5 Jazz progression labs with Shell Voicings,
 * Guide Tones, and Bebop Enclosures.
 */
object CurriculumData {

    data class LessonDef(
        val id: String,
        val level: Int,
        val title: String,
        val summary: String,
        val body: String,
        val tip: String,
        val drillScopeId: String? = null,
        val pieceId: String? = null,
        val demoScore: GuitarScore? = null,
        val demoMarkers: List<FretMarker> = emptyList(),
        val highlightBaixaria: Boolean = false
    )

    data class LevelDef(
        val level: Int,
        val title: String,
        val subtitle: String,
        val tag: String
    )

    data class BaixariaFormula(
        val id: String,
        val name: String,
        val context: String,
        val description: String,
        val relativeEvents: List<Pair<Int, Int>>, // (semitone offset from root, duration ticks)
        val baseMidi: Int, // typically root in bass register E2..D3
        val chordLabels: List<Pair<String, String>>,
        val isMinor: Boolean = false
    )

    data class JazzModule(
        val id: String,
        val name: String,
        val romanPattern: String,
        val summary: String,
        val chords: List<JazzChordStep>
    )

    data class JazzChordStep(
        val roman: String,
        val offsetSemi: Int,
        val quality: String,
        val guide3Offset: Int,
        val guide7Offset: Int,
        val bebopPattern: IntArray // 4 eighth-note offsets (semi from tonic) around chord tones
    )

    private fun miniScore(
        title: String,
        keyFifths: Int,
        isMinor: Boolean,
        beats: Int,
        unit: Int,
        bpm: Int,
        measures: List<ScoreMeasure>,
        swing: Boolean = false
    ): GuitarScore = GuitarScore(
        id = "demo_$title",
        title = title,
        composer = "Exemplo",
        year = "",
        level = 1,
        category = "Exemplo",
        tags = emptyList(),
        keyFifths = keyFifths,
        isMinor = isMinor,
        beatsPerMeasure = beats,
        beatUnit = unit,
        defaultBpm = bpm,
        swing = swing,
        license = "CC0",
        attribution = "",
        description = "",
        measures = measures
    )

    private fun ev(midi: Int, d: Int, tie: Boolean = false) = ScoreEvent(intArrayOf(midi), d, tie)
    private fun ch(vararg midis: Int, d: Int = 12) = ScoreEvent(midis, d)
    private fun rst(d: Int) = ScoreEvent(IntArray(0), d)

    val LEVELS: List<LevelDef> = listOf(
        LevelDef(1, "Alfabetização & Âncoras", "Pentagrama 8vb, cordas soltas e primeiras figuras", "Fundamento"),
        LevelDef(2, "1ª Posição & Ritmo", "Notas naturais (E2–G4), colcheias e 2/4 · 3/4", "Base"),
        LevelDef(3, "Intervalos & Armaduras", "Leitura por salto, Fá♯/Si♭ e 6/8", "Fluência"),
        LevelDef(4, "2 Vozes & Síncope Brasileira", "Independência polegar/dedos, Tárrega e Chiquinha", "Choro I"),
        LevelDef(5, "Baixarias & Contraponto", "Bordões cromáticos, Bach BWV 999 e Callado", "Choro II"),
        LevelDef(6, "Mestrado em Polifonia", "Bourrée BWV 996, Nazareth e João Pernambuco", "Repertório"),
        LevelDef(7, "Escalas, Modos & Ragtime", "Posições altas, modos gregos e pré-jazz", "Ponte Jazz"),
        LevelDef(8, "Improvisação no Jazz", "II–V–I, Guide Tones, Shell Voicings e Enclosures", "Jazz")
    )

    val LESSONS: List<LessonDef> = listOf(
        // Level 1
        LessonDef(
            id = "l1_clef", level = 1,
            title = "O Segredo da Clave de Sol 8vb no Violão",
            summary = "Por que o violão lê uma oitava acima do som real",
            body = "Toda partitura de violão usa a clave de Sol com um pequeno \"8\" embaixo. Isso significa que a nota escrita soa UMA OITAVA ABAIXO — assim quase toda a extensão do violão cabe em uma única pauta sem precisar de duas claves como no piano.\n\nMemorize as 3 âncoras imediatas:\n• Sol (G3, 3ª corda solta): 2ª linha de baixo para cima.\n• Mi (E4, 1ª corda solta): 4º espaço.\n• Mi (E2, 6ª corda solta): abaixo da 3ª linha suplementar inferior.",
            tip = "Não decore uma frase como 'Mi-Sol-Si-Ré-Fá': leia sempre por referência espacial perto das âncoras.",
            drillScopeId = "open_strings",
            demoScore = miniScore("Cordas Soltas", 0, false, 3, 4, 72, listOf(
                ScoreMeasure("E", "6ª", listOf(ev(40, 12), ev(45, 12), ev(50, 12))),
                ScoreMeasure("G–B–e", "3ª–1ª", listOf(ev(55, 12), ev(59, 12), ev(64, 12)))
            )),
            demoMarkers = listOf(
                FretMarker(6, 0, "E", FretDotRole.ROOT),
                FretMarker(5, 0, "A", FretDotRole.SCALE),
                FretMarker(4, 0, "D", FretDotRole.SCALE),
                FretMarker(3, 0, "G", FretDotRole.ROOT),
                FretMarker(2, 0, "B", FretDotRole.SCALE),
                FretMarker(1, 0, "e", FretDotRole.ROOT)
            )
        ),
        LessonDef(
            id = "l1_rhythm", level = 1,
            title = "Duração das Notas & Pulso (4/4 e 3/4)",
            summary = "Semibreve, mínima, semínima e pausa — sentir antes de contar",
            body = "Ler música como português exige sentir o pulso antes de somar frações:\n• Semibreve = 4 tempos (um compasso 4/4 inteiro)\n• Mínima = 2 tempos\n• Semínima = 1 tempo\n• Colcheia = ½ tempo (2 por batida)\n\nEm 3/4 (valsa), a unidade de tempo é a semínima e cabem 3 batidas por compasso.",
            tip = "Toque o exemplo abaixo e bata o pé no tempo 1 de cada compasso.",
            pieceId = "carulli_waltz_c",
            demoScore = miniScore("Figuras", 0, false, 4, 4, 84, listOf(
                ScoreMeasure("C", "I", listOf(ev(60, 48))),
                ScoreMeasure("G7", "V7", listOf(ev(62, 24), ev(64, 12), ev(65, 12)))
            ))
        ),
        LessonDef(
            id = "l1_first_piece", level = 1,
            title = "Primeira Peça Real: Carulli Op. 241",
            summary = "Ligando polegar (baixo) e dedos i-m em Dó Maior",
            body = "A Valsa em Dó Maior de Carulli (1825) mostra a gramática inteira do violão: um baixo suave no tempo 1 (haste para baixo) e dois acordes curtos nos tempos 2 e 3 (haste para cima).\n\nQuando você enxerga as duas hastes como duas vozes independentes, ler violão fica duas vezes mais simples.",
            tip = "Abra a peça no Repertório e ative primeiro só 'Melodia', depois só 'Baixaria', e então 'Ambas'.",
            pieceId = "carulli_waltz_c",
            demoScore = miniScore("Carulli", 0, false, 3, 4, 92, listOf(
                ScoreMeasure("C", "I", listOf(ev(48, 12), ch(60, 64, d = 12), ch(60, 64, d = 12))),
                ScoreMeasure("G7", "V7", listOf(ev(50, 12), ch(59, 65, d = 12), ch(59, 65, d = 12)))
            ))
        ),

        // Level 2
        LessonDef(
            id = "l2_pos1", level = 2,
            title = "Mapa Completo da 1ª Posição",
            summary = "Todas as notas naturais das casas 0 a 3",
            body = "Na 1ª posição (dedo 1 na casa 1, dedo 2 na casa 2, dedo 3 na casa 3), você lê quase todo o repertório clássico iniciante e as linhas de baixo do choro.\n\nDomine essa área no Treino com microfone até reconhecer qualquer nota em menos de 1,5 segundo — sem olhar para a mão esquerda.",
            tip = "Diga o nome da nota em voz baixa enquanto toca: ouvido + olho + dedo criam memória permanente.",
            drillScopeId = "first_pos",
            demoScore = miniScore("1ª Posição", 0, false, 4, 4, 80, listOf(
                ScoreMeasure("C", "I", listOf(ev(48, 6), ev(50, 6), ev(52, 6), ev(53, 6), ev(55, 6), ev(57, 6), ev(59, 6), ev(60, 6))),
                ScoreMeasure("C", "I", listOf(ev(62, 6), ev(64, 6), ev(65, 6), ev(67, 6), ev(65, 6), ev(64, 6), ev(62, 6), ev(60, 6)))
            )),
            demoMarkers = listOf(
                FretMarker(5, 3, "C", FretDotRole.ROOT),
                FretMarker(4, 0, "D", FretDotRole.SCALE),
                FretMarker(4, 2, "E", FretDotRole.GUIDE_TONE),
                FretMarker(4, 3, "F", FretDotRole.SCALE),
                FretMarker(3, 0, "G", FretDotRole.SCALE),
                FretMarker(3, 2, "A", FretDotRole.SCALE),
                FretMarker(2, 0, "B", FretDotRole.GUIDE_TONE),
                FretMarker(2, 1, "C", FretDotRole.ROOT),
                FretMarker(2, 3, "D", FretDotRole.SCALE),
                FretMarker(1, 0, "E", FretDotRole.GUIDE_TONE),
                FretMarker(1, 1, "F", FretDotRole.SCALE),
                FretMarker(1, 3, "G", FretDotRole.SCALE)
            )
        ),
        LessonDef(
            id = "l2_eighths", level = 2,
            title = "Colcheias, Barras de Ligação & 2/4",
            summary = "Como o cérebro lê grupos rítmicos de uma vez (chunking)",
            body = "Músicos fluentes não leem nota por nota como soletrando letras: eles leem GRUPOS ligados por barras (sílabas musicais).\n\nEm 2/4 (o compasso oficial do choro!), dois pares de colcheias formam o pulso inteiro: '1 e 2 e'. No Allegretto de Sor você já vê o baixo parado enquanto a melodia corre em colcheias.",
            tip = "Antes de tocar, leia só o ritmo batendo na tampa do violão.",
            pieceId = "sor_op44_2",
            demoScore = miniScore("2/4", 0, false, 2, 4, 88, listOf(
                ScoreMeasure("C", "I", listOf(ev(48, 6), ev(55, 6), ev(52, 6), ev(60, 6))),
                ScoreMeasure("C", "I", listOf(ev(55, 6), ev(64, 6), ev(60, 12)))
            ))
        ),
        LessonDef(
            id = "l2_key_g", level = 2,
            title = "Primeira Armadura: Sol Maior (Fá♯)",
            summary = "Entendendo o Ciclo de Quintas na prática",
            body = "Um sustenido na armadura (na 5ª linha) avisa que TODO Fá da música é Fá♯ — seja grave (6ª corda, casa 2) ou agudo (1ª corda, casa 2).\n\nNo Minueto em Sol de Bach e na Valsa de Carulli, isso gera o som brilhante de Sol Maior e a sensível que puxa de volta para o acorde de casa.",
            tip = "Regra rápida das armaduras com sustenido: o tom maior está meio-tom ACIMA do último sustenido.",
            pieceId = "bach_minuet_g",
            demoScore = miniScore("Sol Maior", 1, false, 3, 4, 100, listOf(
                ScoreMeasure("G", "I", listOf(ev(62, 12), ev(55, 6), ev(57, 6), ev(59, 6), ev(60, 6))),
                ScoreMeasure("G", "I", listOf(ev(62, 12), ev(55, 12), ev(55, 12)))
            ))
        ),

        // Level 3
        LessonDef(
            id = "l3_intervals", level = 3,
            title = "Leitura por Intervalos & Acidentes",
            summary = "Ler a distância entre notas é mais rápido que nomear cada uma",
            body = "Quando uma nota pula de linha para linha seguinte, é uma 3ª. De espaço para espaço seguinte, também é uma 3ª. De linha para o espaço vizinho, é uma 2ª.\n\nSomado à consciência de sustenidos (♯), bemóis (♭) e bequadros (♮), você passa a ler melodias desconhecidas quase no automático.",
            tip = "Use o modo 'Ouvido' na aba Treino para associar o visual da partitura ao som de cada intervalo!",
            drillScopeId = "accidentals",
            demoScore = miniScore("Intervalos", 0, false, 4, 4, 80, listOf(
                ScoreMeasure("Am", "i", listOf(ev(57, 12), ev(60, 12), ev(59, 12), ev(62, 12))),
                ScoreMeasure("E7", "V7", listOf(ev(60, 12), ev(64, 12), ev(56, 12), ev(57, 12)))
            ))
        ),
        LessonDef(
            id = "l3_68", level = 3,
            title = "Compasso Composto 6/8 & Tercinas",
            summary = "O balanço ternário de Greensleeves e Romance Anônimo",
            body = "No 6/8 as colcheias vêm agrupadas de 3 em 3 (dois grandes tempos por compasso). Já a tercina divide 1 tempo de semínima em 3 notas iguais.\n\nTanto Greensleeves quanto Romance Anônimo usam esse balanço circular — ótimo para desenvolver elegância e leitura contínua.",
            tip = "Conte em voz alta: '1-e-a, 2-e-a' no 6/8.",
            pieceId = "greensleeves",
            demoScore = miniScore("6/8", 0, true, 6, 8, 92, listOf(
                ScoreMeasure("Am", "i", listOf(ev(69, 12), ev(72, 6), ev(74, 12), ev(76, 6))),
                ScoreMeasure("G", "VII", listOf(ev(74, 18), ev(71, 12), ev(67, 6)))
            ))
        ),
        LessonDef(
            id = "l3_carcassi", level = 3,
            title = "Escalas em Fluência: Carcassi Op. 60 nº 1",
            summary = "Ligando todas as 6 cordas em colcheias contínuas",
            body = "O Estudo nº 1 de Matteo Carcassi percorre praticamente toda a 1ª posição em Dó Maior, ensinando seu olho a adiantar a próxima nota (look-ahead).\n\nEnquanto seus dedos tocam o compasso 1, seu olho já deve fotografar o início do compasso 2.",
            tip = "Comece a 60% do andamento e garanta som limpo com alternância i–m.",
            pieceId = "carcassi_op60_01",
            demoScore = miniScore("Carcassi 1", 0, false, 4, 4, 96, listOf(
                ScoreMeasure("C", "I", listOf(ev(48, 6), ev(60, 6), ev(59, 6), ev(57, 6), ev(55, 6), ev(53, 6), ev(52, 6), ev(50, 6)))
            ))
        ),

        // Level 4
        LessonDef(
            id = "l4_syncopation", level = 4,
            title = "A Síncope Brasileira (Semicolcheia · Colcheia · Semicolcheia)",
            summary = "O DNA rítmico do Choro, Maxixe e Samba",
            body = "O ritmo mais importante da música brasileira é a célula 16ª–8ª–16ª (ta-TÁ-ta), onde o acento cai no contratempo. Em 2/4, nossos ticks são 3–6–3 (soma = 12 ticks = 1 tempo).\n\nOuça o exemplo e perceba como Chiquinha Gonzaga em 'Atraente' e 'Corta-Jaca' transforma uma polca europeia em suingue carioca.",
            tip = "Mantenha o baixo (polegar) reto como um relógio enquanto a melodia balança por cima.",
            pieceId = "gonzaga_atraente",
            demoScore = miniScore("Síncope BR", 1, false, 2, 4, 78, listOf(
                ScoreMeasure("G", "I", listOf(ev(71, 3), ev(74, 6), ev(71, 3), ev(67, 3), ev(69, 6), ev(71, 3)), listOf(ev(43, 12), ev(47, 12))),
                ScoreMeasure("D7", "V7", listOf(ev(72, 3), ev(76, 6), ev(72, 3), ev(69, 12)), listOf(ev(50, 12), ev(42, 12)))
            )),
            highlightBaixaria = true
        ),
        LessonDef(
            id = "l4_harmony_funcs", level = 4,
            title = "Funções Harmônicas: Tônica, Subdominante e Dominante",
            summary = "Como ler acordes como história (repouso → viagem → tensão)",
            body = "Toda música tonal respira em três pilares:\n• Tônica (I, vi, iii): sensação de casa e repouso.\n• Subdominante (IV, ii): movimento, abertura, saída de casa.\n• Dominante (V7, vii°): tensão máxima que exige voltar para I.\n\nNo Jazz e no Choro, reconhecer essas funções transforma uma sequência de 32 compassos em 3 gestos simples.",
            tip = "No Repertório, mantenha o botão 'Harmonia' ligado para enxergar os algarismos romanos sobre cada compasso.",
            pieceId = "tarrega_lagrima",
            demoScore = miniScore("I–IV–V7–I", 0, false, 4, 4, 80, listOf(
                ScoreMeasure("Cmaj7", "I", listOf(ch(48, 52, 55, 59, d = 24)), listOf(ev(48, 24))),
                ScoreMeasure("Dm7–G7", "ii–V7", listOf(ch(50, 53, 57, 60, d = 24), ch(43, 53, 55, 59, d = 24)))
            ))
        ),
        LessonDef(
            id = "l4_lagrima", level = 4,
            title = "Leitura em 4 Sustenidos: Lágrima (Tárrega)",
            summary = "Desfazendo o medo de armaduras com muitos sustenidos",
            body = "Lágrima é escrita em Mi Maior (Fá♯, Dó♯, Sol♯, Ré♯). Não tente traduzir mentalmente cada nota com calma — lembre quais cordas/notas já moram com sustenido.\n\nNa Seção B, tudo muda para Mi Menor (apenas Fá♯), oferecendo um contraste emocional inesquecível.",
            tip = "Toque o trecho inicial devagar e sinta a resolução do baixo Si → Mi.",
            pieceId = "tarrega_lagrima",
            demoScore = miniScore("Lágrima", 4, false, 3, 4, 72, listOf(
                ScoreMeasure("E", "I", listOf(ev(68, 12), ev(66, 12), ev(64, 12)), listOf(ev(40, 12), ev(59, 12), ev(59, 12))),
                ScoreMeasure("B7", "V7", listOf(ev(69, 12), ev(68, 12), ev(66, 12)), listOf(ev(47, 12), ev(59, 12), ev(59, 12)))
            ))
        ),

        // Level 5
        LessonDef(
            id = "l5_ledger", level = 5,
            title = "Dominando Linhas Suplementares (Os Bordões)",
            summary = "Ler E2–D3 sem hesitar é a chave das baixarias",
            body = "Muitos violonistas travam nas 3 linhas suplementares abaixo da pauta (cordas 6, 5 e 4). No Choro e no Jazz Walking Bass, é exatamente ali que a mágica acontece!\n\nÂncoras graves:\n• Ré (D3): espaço logo abaixo da 1ª linha.\n• Dó (C3): 1ª linha suplementar inferior.\n• Lá (A2): 2ª linha suplementar inferior.\n• Mi (E2): abaixo da 3ª linha suplementar inferior.",
            tip = "Pratique todos os dias 3 minutos no modo 'Baixarias' da aba Treino.",
            drillScopeId = "bass_lines",
            highlightBaixaria = true,
            demoScore = miniScore("Bordões", 0, false, 4, 4, 72, listOf(
                ScoreMeasure("Baixo", "E2–D3", emptyList(), listOf(ev(40, 12), ev(43, 12), ev(45, 12), ev(47, 12))),
                ScoreMeasure("Baixo", "C3–E3", emptyList(), listOf(ev(48, 12), ev(50, 12), ev(52, 12), ev(48, 12)))
            ))
        ),
        LessonDef(
            id = "l5_baixaria_intro", level = 5,
            title = "O Que É Uma Baixaria de Choro (Contraponto)",
            summary = "Ligar acordes com passagens cromáticas e inversões",
            body = "Baixaria não é um solo aleatório: é uma linha de baixo melódica que conversa com a melodia principal e conecta um acorde ao próximo usando:\n1) Notas do acorde (arpejo e inversões: 3ª e 5ª no baixo)\n2) Notas de passagem diatônicas\n3) Aproximação cromática (meio-tom acima ou abaixo do alvo!).\n\nNo laboratório 'Baixarias (Choro)' da aba Teoria você encontra 10 fórmulas prontas transponíveis.",
            tip = "Ouça a voz azul destacada em 'Flor Amorosa' de Joaquim Callado.",
            pieceId = "callado_flor_amorosa",
            highlightBaixaria = true,
            demoScore = miniScore("Descida Am", 0, true, 2, 4, 74, listOf(
                ScoreMeasure("Am→G", "i→bVII", listOf(ev(69, 24)), listOf(ev(45, 6), ev(43, 6), ev(41, 6), ev(40, 6))),
                ScoreMeasure("E7→Am", "V7→i", listOf(ev(71, 12), ev(69, 12)), listOf(ev(40, 6), ev(44, 6), ev(45, 12)))
            ))
        ),
        LessonDef(
            id = "l5_bach999", level = 5,
            title = "Harmonia em Arpejos: Bach BWV 999",
            summary = "Enxergando acordes inteiros através de notas soltas",
            body = "O Prelúdio em Ré Menor (BWV 999) parece cheio de notas, mas na prática é um acorde por compasso sobre uma nota pedal (Ré).\n\nEsse é o exato mesmo treino mental de um guitarrista de Jazz: olhar para uma chuva de notas e enxergar imediatamente a cifra subjacente.",
            tip = "No Repertório, tente dizer o nome do acorde antes de tocar cada compasso.",
            pieceId = "bach_prelude_bwv999"
        ),

        // Level 6
        LessonDef(
            id = "l6_polyphony", level = 6,
            title = "Polifonia Independente: Bach Bourrée BWV 996",
            summary = "Sustentar duas melodias vivas no mesmo instrumento",
            body = "A Bourrée em Mi Menor de Bach une tudo que você construiu: leitura ágil, armadura de 1 sustenido, acidentes expressivos (Ré♯ sensível de Mi menor) e total independência entre voz aguda e voz grave.\n\nCuriosidade: todo chorão clássico e todo grande improvisador de jazz bebia na fonte de Bach!",
            tip = "Use o Loop A–B tocando de 2 em 2 compassos para consolidar os trechos mais densos.",
            pieceId = "bach_bourree_bwv996"
        ),
        LessonDef(
            id = "l6_nazareth", level = 6,
            title = "O Choro Clássico: Ernesto Nazareth & João Pernambuco",
            summary = "Brejeiro, Odeon e Sons de Carrilhões no violão",
            body = "Ernesto Nazareth uniu Chopin, o lundu e o maxixe. Já João Pernambuco traduziu essa linguagem diretamente para a alma do violão brasileiro.\n\nEstude 'Brejeiro' pela malícia rítmica, 'Odeon' pelo contraponto no baixo e 'Sons de Carrilhões' pela sonoridade de sinos (campanella).",
            tip = "Pratique primeiro em 60% do andamento e aumente para 75%, 90% e 100% mantendo a síncope leve.",
            pieceId = "pernambuco_sons_carrilhoes"
        ),
        LessonDef(
            id = "l6_positions", level = 6,
            title = "Mudança de Posição & Leitura na Casa 5",
            summary = "A mesma nota escrita em múltiplos lugares do braço",
            body = "O maior desafio do violão é escolher ONDE tocar uma nota lida na partitura. Por exemplo, o Mi4 (4º espaço) é a 1ª corda solta, a 2ª corda na casa 5 ou a 3ª corda na casa 9!\n\nAo dominar a 5ª posição (dedo 1 na casa 5), você ganha timbre mais quente, vibrato natural e acesso aos desenhos de Jazz.",
            tip = "Treine no escopo 'Posição V' na aba Treino — tente não usar nenhuma corda solta.",
            drillScopeId = "pos_v",
            demoMarkers = listOf(
                FretMarker(6, 5, "A", FretDotRole.ROOT),
                FretMarker(6, 7, "B", FretDotRole.SCALE),
                FretMarker(6, 8, "C", FretDotRole.SCALE),
                FretMarker(5, 5, "D", FretDotRole.SCALE),
                FretMarker(5, 7, "E", FretDotRole.GUIDE_TONE),
                FretMarker(4, 5, "G", FretDotRole.SCALE),
                FretMarker(4, 7, "A", FretDotRole.ROOT),
                FretMarker(3, 5, "C", FretDotRole.SCALE),
                FretMarker(2, 5, "E", FretDotRole.GUIDE_TONE),
                FretMarker(2, 6, "F", FretDotRole.SCALE),
                FretMarker(1, 5, "A", FretDotRole.ROOT)
            )
        ),

        // Level 7
        LessonDef(
            id = "l7_modes", level = 7,
            title = "Modos Gregos & Campo Harmônico com 7ª",
            summary = "Dórico, Mixolídio e Lídio — o colorido do Jazz",
            body = "Cada grau da escala maior gera uma tétrade e um modo:\n• Imaj7 → Jônio (ou Lídio para mais brilho)\n• ii7 → Dórico (a 6ª maior é assinatura jazzística!)\n• V7 → Mixolídio (ou Alterada em tensão máxima)\n• viiø7 → Lócrio\n\nNão veja modos como 'escalas diferentes para decorar' — ouça-os como cores emocionais sobre um acorde.",
            tip = "Abra a aba Teoria → Escalas & Harmonia e toque os acordes do campo harmônico para ouvir cada modo.",
            pieceId = "canhoto_abismo_rosas"
        ),
        LessonDef(
            id = "l7_ragtime", level = 7,
            title = "Ragtime: A Ponte Entre o Choro e o Jazz",
            summary = "Scott Joplin (1902) e o nascimento do Swing",
            body = "Em 'The Entertainer' (1902), Scott Joplin usava quase a mesma matemática rítmica de Chiquinha Gonzaga e Nazareth: baixos alternados no tempo forte e melodias sincopadas antecipando a harmonia.\n\nDominar essas antecipações rítmicas é exatamente o que faz um solo soar com swing de verdade.",
            tip = "Note como as colcheias ligadas cruzam o tempo 2 e empurram a música para frente.",
            pieceId = "joplin_entertainer"
        ),
        LessonDef(
            id = "l7_secondary", level = 7,
            title = "Dominantes Secundários & Diminutos de Passagem",
            summary = "Por que 'V7/ii' e '#idim7' deixam qualquer música sofisticada",
            body = "No Choro e no Jazz, você raramente fica preso aos 7 acordes da tonalidade. Você prepara qualquer acorde diatônico usando o dominante dele (ex.: em Dó, A7 prepara Dm7; D7 prepara G7).\n\nOu coloca um acorde diminuto subindo meio-tom no baixo (C → C#°7 → Dm7), criando uma baixaria irresistível.",
            tip = "Teste a fórmula 'I → #i° → ii → V7' no laboratório de Baixarias.",
            pieceId = "nazareth_brejeiro"
        ),

        // Level 8
        LessonDef(
            id = "l8_guide_tones", level = 8,
            title = "Guide Tones (3ª e 7ª): O Segredo da Improvisação no Jazz",
            summary = "Como soar dentro das mudanças harmônicas com apenas 2 notas",
            body = "Em um II–V–I (ex.: Dm7 → G7 → Cmaj7), as notas mais poderosas NÃO são a tônica nem a 5ª — são a **3ª e a 7ª** (guide tones), pois elas definem a qualidade do acorde e se movem por apenas meio-tom:\n• Dm7: Fá (3ª) e Dó (7ª)\n• G7: Fá (7ª) e Si (3ª) ← Dó desceu meio-tom!\n• Cmaj7: Mi (3ª) e Si (7ª) ← Fá desceu meio-tom!\n\nConecte essas notas em qualquer solo e você imediatamente soará como um músico de Jazz.",
            tip = "Abra Teoria → Jazz & Improv e ouça a linha de Guide Tones nos 12 tons!",
            pieceId = "st_james_infirmary_jazz",
            demoScore = miniScore("Guide Tones", 0, false, 4, 4, 96, listOf(
                ScoreMeasure("Dm7", "ii7", listOf(ev(65, 24), ev(60, 24)), listOf(ev(50, 48))),
                ScoreMeasure("G7", "V7", listOf(ev(65, 24), ev(59, 24)), listOf(ev(43, 48))),
                ScoreMeasure("Cmaj7", "Imaj7", listOf(ev(64, 24), ev(59, 24)), listOf(ev(48, 48)))
            ), swing = true)
        ),
        LessonDef(
            id = "l8_shell_voicings", level = 8,
            title = "Shell Voicings & Acompanhamento Jazz Guitar",
            summary = "Acordes leves de 3 notas (Tônica + 3ª + 7ª) que abrem espaço",
            body = "No violão jazz (Freddie Green, Wes Montgomery, Joe Pass), acordes de 6 cordas embolam o som. Os *Shell Voicings* usam apenas 3 notas (Tônica + 3ª + 7ª) com raiz na 6ª ou 5ª corda.\n\nResultado: som cristalino, troca ultra-rápida e liberdade total para adicionar 9ª, 13ª ou conduzir melodias no agudo (*chord-melody*).",
            tip = "Veja os shapes amarelos (guide tones) e verdes (tônica) em Teoria → Jazz & Improv.",
            pieceId = "st_james_infirmary_jazz"
        ),
        LessonDef(
            id = "l8_enclosures", level = 8,
            title = "Escala Alterada, Bebop & Enclosures",
            summary = "Cercando notas-alvo com cromatismo sobre o II–V–I",
            body = "Um *enclosure* cerca uma nota-alvo do acorde (ex.: a 3ª do acorde de chegada) tocando a nota acima e a nota abaixo antes de pousar nela.\n\nSomado à escala Alterada (menor melódica meio-tom acima do V7) e ao Swing (colcheia atrasada ~62/38), você fecha o ciclo completo: do zero absoluto até improvisar em Jazz Blues e Choros!",
            tip = "Pratique o 'Estudo Jazz Blues & II–V–I (Fá)' com Swing ativado e transponha ideias pelo braço todo.",
            pieceId = "jazz_blues_iivi_etude"
        )
    )

    val BAIXARIAS: List<BaixariaFormula> = listOf(
        BaixariaFormula(
            id = "b_v7_i_asc", name = "Subida Clássica V7 → I", context = "Choro / Samba",
            description = "A frase mais famosa do violão de 7 cordas: percorre o arpejo ascendente do dominante até a tônica.",
            relativeEvents = listOf(0 to 6, 4 to 6, 7 to 6, 10 to 6, 9 to 6, 7 to 6, 5 to 6, 4 to 6, 0 to 24),
            baseMidi = 43,
            chordLabels = listOf("G7" to "V7", "C" to "I")
        ),
        BaixariaFormula(
            id = "b_chr_desc_vi", name = "Descida Cromática I → vi", context = "Choro / Valsa",
            description = "Condução suave que desce por grau conjunto / cromatismo da tônica até o relativo menor.",
            relativeEvents = listOf(0 to 12, -1 to 6, -2 to 6, -3 to 24),
            baseMidi = 48,
            chordLabels = listOf("C–C/B–C/Bb" to "I", "Am" to "vi")
        ),
        BaixariaFormula(
            id = "b_dim_pass", name = "Aproximação Diminuta I → #i° → ii", context = "Choro / Jazz",
            description = "Insere o diminuto de passagem subindo meio-tom entre o I e o ii7 (ou entre IV e V7).",
            relativeEvents = listOf(0 to 12, 1 to 12, 2 to 12, 7 to 12),
            baseMidi = 48,
            chordLabels = listOf("C–C#°" to "I–#i°", "Dm7–G7" to "ii–V7")
        ),
        BaixariaFormula(
            id = "b_subdom", name = "Saída para Subdominante I → I7/3 → IV", context = "Choro / Bossa",
            description = "Prepara o IV grau usando a 3ª maior (E) no baixo como ponte melódica irresistível.",
            relativeEvents = listOf(0 to 6, 2 to 6, 4 to 6, 5 to 6, 5 to 12, 4 to 6, 2 to 6),
            baseMidi = 48,
            chordLabels = listOf("C–C7/E" to "I–V7/IV", "F" to "IV")
        ),
        BaixariaFormula(
            id = "b_minor_cliche", name = "Clichê Menor (Descida Lamentosa)", context = "Choro Menor / Seresta",
            description = "A alma de 'Odeon' e 'Carinhoso'-style choros: o baixo desce da tônica menor até a dominante V7.",
            relativeEvents = listOf(0 to 12, -2 to 12, -4 to 12, -5 to 12),
            baseMidi = 45,
            chordLabels = listOf("Am–Am/G" to "i", "Fmaj7–E7" to "VI–V7"),
            isMinor = true
        ),
        BaixariaFormula(
            id = "b_minor_run", name = "Baixaria Menor de Retorno (V7 → i)", context = "Choro Menor",
            description = "Semicolcheias características ligando o acorde dominante (com 3ª maior) de volta ao repouso menor.",
            relativeEvents = listOf(7 to 6, 9 to 6, 11 to 6, 12 to 6, 11 to 6, 9 to 6, 7 to 6, 5 to 6, 4 to 24),
            baseMidi = 40,
            chordLabels = listOf("E7" to "V7", "Am" to "i"),
            isMinor = true
        ),
        BaixariaFormula(
            id = "b_turnaround", name = "Turnaround Clássico I–VI7–ii–V7", context = "Choro / Jazz",
            description = "Fórmula de volta (turnaround) para repetir a seção A de qualquer choro ou standard.",
            relativeEvents = listOf(0 to 12, -3 to 12, 2 to 12, -5 to 12),
            baseMidi = 48,
            chordLabels = listOf("C–A7" to "I–VI7", "Dm7–G7" to "ii–V7")
        ),
        BaixariaFormula(
            id = "b_chr_approach", name = "Aproximação Cromática Dupla", context = "7 Cordas / Bebop",
            description = "Cerca a tônica do acorde alvo vindo dois semitons acima ou abaixo — puro sabor carioca!",
            relativeEvents = listOf(0 to 12, 4 to 6, 6 to 6, 7 to 12, 6 to 6, 5 to 6),
            baseMidi = 48,
            chordLabels = listOf("C–G7" to "I–V7", "G7–C" to "V7–I")
        ),
        BaixariaFormula(
            id = "b_inversions", name = "Condução por Inversões (I → V/7 → vi)", context = "Clássico / Choro",
            description = "Mantém o baixo sempre em graus conjuntos (Dó–Si–Lá–Sol–Fá–Mi) para máxima elegância.",
            relativeEvents = listOf(0 to 12, -1 to 12, -3 to 12, -5 to 12, -7 to 12, -8 to 12),
            baseMidi = 55,
            chordLabels = listOf("G–D/F#" to "I–V", "Em–Bm–C–D7" to "vi–iii–IV–V")
        ),
        BaixariaFormula(
            id = "b_syncop_maxixe", name = "Levada Baixo Maxixe / Polca", context = "Maxixe / Nazareth",
            description = "Combina o bordão sincopado com saltos de 5ª para sustentar sozinho o balanço do choro.",
            relativeEvents = listOf(0 to 3, 7 to 6, 0 to 3, 4 to 6, 7 to 6, 0 to 3, 7 to 6, 0 to 3, 5 to 6, 7 to 6),
            baseMidi = 43,
            chordLabels = listOf("G" to "I", "G–D7" to "I–V7")
        )
    )

    val JAZZ_MODULES: List<JazzModule> = listOf(
        JazzModule(
            id = "j_iivi_maj",
            name = "II–V–I Maior",
            romanPattern = "ii7 → V7 → Imaj7",
            summary = "A célula mais importante do Jazz inteiro. Observe a 7ª do ii7 descer meio-tom para virar a 3ª do V7, e a 7ª do V7 virar a 3ª do Imaj7.",
            chords = listOf(
                JazzChordStep("ii7", 2, "m7", 5, 0, intArrayOf(5, 9, 12, 16)),
                JazzChordStep("V7", 7, "7", 11, 5, intArrayOf(11, 8, 5, 4)),
                JazzChordStep("Imaj7", 0, "maj7", 4, 11, intArrayOf(4, 7, 11, 14)),
                JazzChordStep("VI7", 9, "7", 1, 7, intArrayOf(13, 10, 7, 5))
            )
        ),
        JazzModule(
            id = "j_iivi_min",
            name = "II–V–i Menor",
            romanPattern = "iiø7 → V7alt → im7",
            summary = "O coração de 'Autumn Leaves', 'Blue Bossa' e dos choros menores. A tensão ♭9/#5 no V7alt resolve dramaticamente na 5ª ou ♭3 do im7.",
            chords = listOf(
                JazzChordStep("iiø7", 2, "m7b5", 5, 0, intArrayOf(5, 8, 12, 14)),
                JazzChordStep("V7alt", 7, "7alt", 11, 5, intArrayOf(15, 11, 8, 5)),
                JazzChordStep("im7", 0, "m7", 3, 10, intArrayOf(3, 7, 10, 14)),
                JazzChordStep("im6", 0, "m7", 3, 9, intArrayOf(12, 9, 7, 3))
            )
        ),
        JazzModule(
            id = "j_blues",
            name = "Jazz Blues (Turnaround)",
            romanPattern = "I7 → IV7 → ii7 → V7",
            summary = "Troque a pentatônica fixa por alvo nas 3ªs e 7ªs de cada dominante — especialmente a descida ♭7 do I7 para a 3ª do IV7!",
            chords = listOf(
                JazzChordStep("I7", 0, "7", 4, 10, intArrayOf(4, 7, 10, 9)),
                JazzChordStep("IV7", 5, "7", 9, 3, intArrayOf(9, 12, 15, 14)),
                JazzChordStep("ii7", 2, "m7", 5, 0, intArrayOf(5, 7, 9, 12)),
                JazzChordStep("V7", 7, "7", 11, 5, intArrayOf(11, 8, 5, 4))
            )
        ),
        JazzModule(
            id = "j_rhythm",
            name = "Rhythm Changes (Seção A)",
            romanPattern = "Imaj7 → VI7 → ii7 → V7",
            summary = "Esqueleto harmônico de centenas de standards bebop. Pratique enxergar as notas-guia sem correr!",
            chords = listOf(
                JazzChordStep("Imaj7", 0, "maj7", 4, 11, intArrayOf(4, 7, 9, 11)),
                JazzChordStep("VI7", 9, "7", 1, 7, intArrayOf(1, 4, 7, 6)),
                JazzChordStep("ii7", 2, "m7", 5, 0, intArrayOf(5, 9, 12, 11)),
                JazzChordStep("V7", 7, "7", 11, 5, intArrayOf(11, 9, 5, 4))
            )
        ),
        JazzModule(
            id = "j_tritone",
            name = "Substituição Tritônica (subV7)",
            romanPattern = "ii7 → ♭II7 → Imaj7",
            summary = "Truque genial do Jazz e da Bossa: troque o V7 pelo dominante a um trítono de distância (♭II7). Ele tem as MESMAS guide tones trocadas e cria baixo cromático!",
            chords = listOf(
                JazzChordStep("ii7", 2, "m7", 5, 0, intArrayOf(5, 9, 12, 14)),
                JazzChordStep("subV7", 1, "7#11", 5, 11, intArrayOf(13, 11, 7, 5)),
                JazzChordStep("Imaj7", 0, "maj7", 4, 11, intArrayOf(4, 7, 11, 14)),
                JazzChordStep("V7alt", 7, "7alt", 11, 5, intArrayOf(10, 8, 5, 4))
            )
        )
    )

    fun buildBaixariaScore(formula: BaixariaFormula, keyPc: Int): GuitarScore {
        // Choose comfortable bass root in MIDI 40..51
        var root = 40 + ((keyPc - 4) % 12 + 12) % 12 // E2=40..Eb3=51
        if (formula.id == "b_v7_i_asc" || formula.id == "b_syncop_maxixe") root = 40 + ((keyPc - 4) % 12 + 12) % 12
        val totalTicks = formula.relativeEvents.sumOf { it.second }
        val barTicks = 48
        val bars = ArrayList<ScoreMeasure>()
        var cur = ArrayList<ScoreEvent>()
        var sum = 0
        var cIdx = 0
        for ((semi, dur) in formula.relativeEvents) {
            var m = root + semi
            while (m < 40) m += 12
            while (m > 62) m -= 12
            cur.add(ev(m, dur))
            sum += dur
            if (sum >= barTicks) {
                val (ch, rom) = formula.chordLabels.getOrElse(cIdx) { "" to "" }
                bars.add(ScoreMeasure(ch, rom, emptyList(), cur))
                cur = ArrayList()
                sum = 0
                cIdx++
            }
        }
        if (cur.isNotEmpty()) {
            if (sum < barTicks) cur.add(rst(barTicks - sum))
            val (ch, rom) = formula.chordLabels.getOrElse(cIdx) { "" to "" }
            bars.add(ScoreMeasure(ch, rom, emptyList(), cur))
        }
        val keyFifths = MusicTheory.KEY_FIFTHS_BY_PC[((keyPc % 12) + 12) % 12]
        return miniScore(
            title = formula.name,
            keyFifths = if (formula.isMinor) 0 else keyFifths,
            isMinor = formula.isMinor,
            beats = 4,
            unit = 4,
            bpm = if (totalTicks > 48) 76 else 80,
            measures = bars
        )
    }

    fun buildJazzScore(module: JazzModule, keyPc: Int, mode: Int): GuitarScore {
        // mode: 0 = Guide Tones, 1 = Shell Voicings, 2 = Bebop Phrase / Enclosures
        val keyFifths = MusicTheory.KEY_FIFTHS_BY_PC[((keyPc % 12) + 12) % 12]
        val bars = ArrayList<ScoreMeasure>(module.chords.size)
        for (step in module.chords) {
            val chordRootPc = (keyPc + step.offsetSemi) % 12
            val chordName = MusicTheory.KEY_NAMES_CIFRA[chordRootPc] + step.quality
            val bassMidi = (40 + ((chordRootPc - 4) % 12 + 12) % 12)
            when (mode) {
                0 -> {
                    var g3 = 60 + ((keyPc + step.guide3Offset) % 12)
                    var g7 = 60 + ((keyPc + step.guide7Offset) % 12)
                    while (g3 > 74) g3 -= 12
                    while (g7 > 74) g7 -= 12
                    bars.add(
                        ScoreMeasure(
                            chordName, step.roman,
                            listOf(ev(g3, 24), ev(g7, 24)),
                            listOf(ev(bassMidi, 48))
                        )
                    )
                }
                1 -> {
                    var g3 = bassMidi + (((step.guide3Offset - (chordRootPc - keyPc)) % 12 + 12) % 12)
                    var g7 = bassMidi + (((step.guide7Offset - (chordRootPc - keyPc)) % 12 + 12) % 12)
                    while (g3 <= bassMidi + 2) g3 += 12
                    while (g7 <= bassMidi + 2) g7 += 12
                    while (g3 > 71) g3 -= 12
                    while (g7 > 71) g7 -= 12
                    bars.add(
                        ScoreMeasure(
                            chordName, step.roman,
                            listOf(ch(g3, g7, d = 24), ch(g3, g7, d = 24)),
                            listOf(ev(bassMidi, 24), ev(bassMidi, 24))
                        )
                    )
                }
                else -> {
                    val v1 = ArrayList<ScoreEvent>()
                    for (k in 0 until 8) {
                        val off = step.bebopPattern[k % step.bebopPattern.size]
                        var m = 60 + ((keyPc + off) % 12)
                        if (k >= 4) m += (if (k % 2 == 0) 2 else 0)
                        while (m < 57) m += 12
                        while (m > 79) m -= 12
                        v1.add(ev(m, 6))
                    }
                    bars.add(
                        ScoreMeasure(
                            chordName, step.roman,
                            v1,
                            listOf(ev(bassMidi, 24), ev(minOf(60, bassMidi + 7), 24))
                        )
                    )
                }
            }
        }
        return miniScore(
            title = module.name,
            keyFifths = keyFifths,
            isMinor = module.id.contains("min"),
            beats = 4,
            unit = 4,
            bpm = 104,
            measures = bars,
            swing = true
        )
    }
}
