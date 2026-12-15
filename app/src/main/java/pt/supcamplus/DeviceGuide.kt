package pt.supcamplus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView

// Guia de recuperação para Android próprio com ecrã danificado (ex. Nokia 8).
// Não faz nada sozinho: o cliente ADB sobre USB-OTG exige o protocolo de autenticação
// (troca de chave RSA) do adb, que não foi feito aqui para não entregar algo não testado
// num telemóvel real — por agora, os passos abaixo usam um PC, que já faz isso de forma fiável.
class DeviceGuide(private val act: android.app.Activity) : LinearLayout(act) {

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12))

        val content = LinearLayout(act)
        content.orientation = VERTICAL

        addView(Ui.text(act, "Recuperar Android com ecrã danificado (ex. Nokia 8)", 16f, Ui.TEXT, true))
        addView(
            Ui.text(
                act,
                "Esta parte ainda não liga sozinha ao telemóvel partido — isso exige recriar o protocolo de autenticação do ADB (troca de chave) dentro desta app, o que não quero entregar sem testar num aparelho real. Por agora segue estes passos com um PC, que fazem o mesmo de forma já comprovada.",
                13f, Ui.MUTED
            ), Ui.lp(act, -1, -2, t = 8, b = 8)
        )

        val sv = ScrollView(act)
        sv.addView(content)
        addView(sv, Ui.lp(act, -1, 0, weight = 1f))

        fun s(title: String, body: String, copy: String? = null) {
            content.addView(Ui.text(act, title, 15f, Ui.ACCENT, true), Ui.lp(act, -1, -2, t = 16, b = 4))
            content.addView(Ui.text(act, body, 14f, Ui.TEXT), Ui.lp(act, -1, -2, b = if (copy == null) 4 else 8))
            if (copy != null) {
                content.addView(Ui.button(act, "Copiar comando", false) {
                    val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("comando", copy))
                }, Ui.lp(act, -2, -2, b = 4))
            }
        }

        s(
            "1. Testa já com o PC",
            "Instala \"Android Platform Tools\" num PC/Mac, liga o telemóvel por USB-C e corre no terminal:",
            "adb devices"
        )
        content.addView(
            Ui.text(
                act,
                "Se aparecer o ID seguido de \"device\" (não \"unauthorized\"), já estava autorizado e consegues copiar tudo:",
                13f, Ui.MUTED
            ), Ui.lp(act, -1, -2, b = 4)
        )
        content.addView(Ui.button(act, "Copiar comando", false) {
            val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("comando", "adb pull /sdcard/ ./nokia8_backup"))
        }, Ui.lp(act, -2, -2, b = 8))

        s(
            "2. Se pedir autorização (\"unauthorized\")",
            "Precisas de ver o ecrã para aceitar o diálogo. Ativa o TalkBack às cegas: logo a seguir ao telemóvel vibrar ao ligar, mantém os DOIS botões de volume premidos ao mesmo tempo durante uns 3 segundos. O telemóvel passa a falar o que toca o dedo, e consegues navegar por gestos até aceitar o pedido de depuração USB."
        )

        s(
            "3. Alternativa: ver o ecrã real",
            "Se tiveres um adaptador USB-C → HDMI, testa ligar o telemóvel a uma TV/monitor. O Nokia 8 (Snapdragon 835) pode suportar saída de vídeo por essa porta (não garantido, mas é rápido de testar) — resolve tudo visualmente, sem TalkBack nem ADB."
        )

        s(
            "4. Se nada resultar",
            "Sem ADB autorizado, sem resposta ao TalkBack e sem saída de vídeo, os dados só saem abrindo o aparelho e lendo a memória diretamente (\"chip-off\"), trabalho de laboratório especializado — não é algo para tentar em casa."
        )

        content.addView(
            Ui.text(
                act,
                "A consola USB (aba anterior) já liga a qualquer equipamento próprio por série/bruto — útil para a câmara antiga. Para ligar diretamente a outro Android por aqui (sem PC), diz-me quando tiveres o Nokia 8 à mão para testarmos o cliente ADB em conjunto, passo a passo.",
                13f, Ui.MUTED
            ), Ui.lp(act, -1, -2, t = 16)
        )
    }
}
