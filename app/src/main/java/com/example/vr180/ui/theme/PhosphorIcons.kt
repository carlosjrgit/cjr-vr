package com.example.vr180.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Ícones geométricos no padrão Phosphor Icons (grid 256×256, traço Regular = 16,
 * peso Fill reservado para estados ativos / selecionados).
 */
object PhosphorIcons {

    private fun regularIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 256f,
        viewportHeight = 256f,
    ).apply(block).build()

    private fun ImageVector.Builder.stroke(block: PathBuilder.() -> Unit) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 16f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun ImageVector.Builder.fill(
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = fillType,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t)
        lineTo(r - rad, t)
        arcTo(rad, rad, 0f, false, true, r, t + rad)
        lineTo(r, b - rad)
        arcTo(rad, rad, 0f, false, true, r - rad, b)
        lineTo(l + rad, b)
        arcTo(rad, rad, 0f, false, true, l, b - rad)
        lineTo(l, t + rad)
        arcTo(rad, rad, 0f, false, true, l + rad, t)
        close()
    }

    /** Fontes de vídeo / Pasta (Regular) */
    val FolderRegular: ImageVector by lazy {
        regularIcon("FolderRegular") {
            stroke {
                moveTo(32f, 200f)
                verticalLineTo(64f)
                arcTo(8f, 8f, 0f, false, true, 40f, 56f)
                horizontalLineTo(93.33f)
                arcTo(8f, 8f, 0f, false, true, 99f, 58.34f)
                lineTo(128f, 88f)
                horizontalLineTo(216f)
                arcTo(8f, 8f, 0f, false, true, 224f, 96f)
                verticalLineTo(200f)
                arcTo(8f, 8f, 0f, false, true, 216f, 208f)
                horizontalLineTo(40f)
                arcTo(8f, 8f, 0f, false, true, 32f, 200f)
                close()
            }
        }
    }

    /** Fontes de vídeo / Pasta (Fill - estado ativo) */
    val FolderFill: ImageVector by lazy {
        regularIcon("FolderFill") {
            fill {
                moveTo(216f, 80f)
                horizontalLineTo(131.31f)
                lineTo(104.69f, 53.37f)
                arcTo(16f, 16f, 0f, false, false, 93.37f, 48f)
                horizontalLineTo(40f)
                arcTo(16f, 16f, 0f, false, false, 24f, 64f)
                verticalLineTo(200f)
                arcTo(16f, 16f, 0f, false, false, 40f, 216f)
                horizontalLineTo(216f)
                arcTo(16f, 16f, 0f, false, false, 232f, 200f)
                verticalLineTo(96f)
                arcTo(16f, 16f, 0f, false, false, 216f, 80f)
                close()
            }
        }
    }

    /** NAS / Servidor SMB (HardDrives Regular) */
    val HardDrivesRegular: ImageVector by lazy {
        regularIcon("HardDrivesRegular") {
            stroke {
                roundRect(40f, 48f, 216f, 112f, 8f)
                roundRect(40f, 144f, 216f, 208f, 8f)
            }
            fill {
                circle(180f, 80f, 10f)
                circle(180f, 176f, 10f)
            }
        }
    }

    /** Vídeo (FilmStrip Regular) */
    val FilmStripRegular: ImageVector by lazy {
        regularIcon("FilmStripRegular") {
            stroke {
                roundRect(32f, 48f, 224f, 208f, 8f)
                moveTo(32f, 80f); lineTo(224f, 80f)
                moveTo(32f, 176f); lineTo(224f, 176f)
                moveTo(128f, 48f); lineTo(128f, 208f)
                moveTo(80f, 48f); lineTo(80f, 80f)
                moveTo(176f, 48f); lineTo(176f, 80f)
                moveTo(80f, 176f); lineTo(80f, 208f)
                moveTo(176f, 176f); lineTo(176f, 208f)
            }
        }
    }

    /** Configurações (GearSix Regular) */
    val GearSixRegular: ImageVector by lazy {
        regularIcon("GearSixRegular") {
            stroke {
                circle(128f, 128f, 40f)
                moveTo(128f, 32f); lineTo(128f, 56f)
                moveTo(128f, 200f); lineTo(128f, 224f)
                moveTo(44.86f, 80f); lineTo(65.65f, 92f)
                moveTo(190.35f, 164f); lineTo(211.14f, 176f)
                moveTo(44.86f, 176f); lineTo(65.65f, 164f)
                moveTo(190.35f, 92f); lineTo(211.14f, 80f)
                circle(128f, 128f, 76f)
            }
        }
    }

    /** Configurações (GearSix Fill - estado ativo) */
    val GearSixFill: ImageVector by lazy {
        regularIcon("GearSixFill") {
            fill(PathFillType.EvenOdd) {
                circle(128f, 128f, 80f)
                circle(128f, 128f, 36f)
            }
            stroke {
                moveTo(128f, 28f); lineTo(128f, 52f)
                moveTo(128f, 204f); lineTo(128f, 228f)
                moveTo(41.4f, 78f); lineTo(62.2f, 90f)
                moveTo(193.8f, 166f); lineTo(214.6f, 178f)
                moveTo(41.4f, 178f); lineTo(62.2f, 166f)
                moveTo(193.8f, 90f); lineTo(214.6f, 78f)
            }
        }
    }

    /** Sobre (Info Regular) */
    val InfoRegular: ImageVector by lazy {
        regularIcon("InfoRegular") {
            stroke {
                circle(128f, 128f, 96f)
                moveTo(120f, 120f)
                horizontalLineTo(128f)
                verticalLineTo(176f)
                horizontalLineTo(136f)
            }
            fill {
                circle(126f, 84f, 12f)
            }
        }
    }

    /** Sobre (Info Fill - estado ativo) */
    val InfoFill: ImageVector by lazy {
        regularIcon("InfoFill") {
            fill(PathFillType.EvenOdd) {
                circle(128f, 128f, 100f)
                circle(128f, 84f, 12f)
                roundRect(118f, 114f, 138f, 180f, 8f)
            }
        }
    }

    /** Voltar (ArrowLeft Regular) */
    val ArrowLeft: ImageVector by lazy {
        regularIcon("ArrowLeft") {
            stroke {
                moveTo(216f, 128f); lineTo(40f, 128f)
                moveTo(112f, 56f); lineTo(40f, 128f); lineTo(112f, 200f)
            }
        }
    }

    /** Seta para cima */
    val ArrowUp: ImageVector by lazy {
        regularIcon("ArrowUp") {
            stroke {
                moveTo(128f, 216f); lineTo(128f, 40f)
                moveTo(56f, 112f); lineTo(128f, 40f); lineTo(200f, 112f)
            }
        }
    }

    /** Seta para baixo */
    val ArrowDown: ImageVector by lazy {
        regularIcon("ArrowDown") {
            stroke {
                moveTo(128f, 40f); lineTo(128f, 216f)
                moveTo(56f, 144f); lineTo(128f, 216f); lineTo(200f, 144f)
            }
        }
    }

    /** CaretRight (chevron discreto) */
    val CaretRight: ImageVector by lazy {
        regularIcon("CaretRight") {
            stroke {
                moveTo(96f, 48f); lineTo(176f, 128f); lineTo(96f, 208f)
            }
        }
    }

    /** Adicionar (Plus) */
    val Plus: ImageVector by lazy {
        regularIcon("Plus") {
            stroke {
                moveTo(40f, 128f); lineTo(216f, 128f)
                moveTo(128f, 40f); lineTo(128f, 216f)
            }
        }
    }

    /** Diminuir (Minus) */
    val Minus: ImageVector by lazy {
        regularIcon("Minus") {
            stroke {
                moveTo(40f, 128f); lineTo(216f, 128f)
            }
        }
    }

    /** Pesquisar rede (MagnifyingGlass) */
    val MagnifyingGlass: ImageVector by lazy {
        regularIcon("MagnifyingGlass") {
            stroke {
                circle(112f, 112f, 76f)
                moveTo(166f, 166f); lineTo(224f, 224f)
            }
        }
    }

    /** Calibração de tela (Ruler) */
    val Ruler: ImageVector by lazy {
        regularIcon("Ruler") {
            stroke {
                roundRect(32f, 80f, 224f, 176f, 8f)
                moveTo(80f, 80f); lineTo(80f, 124f)
                moveTo(128f, 80f); lineTo(128f, 136f)
                moveTo(176f, 80f); lineTo(176f, 124f)
            }
        }
    }

    /** Giroscópio (Compass) */
    val Compass: ImageVector by lazy {
        regularIcon("Compass") {
            stroke {
                circle(128f, 128f, 96f)
                moveTo(172f, 84f); lineTo(148f, 148f); lineTo(84f, 172f); lineTo(108f, 108f); close()
            }
        }
    }

    /** Óculos VR / Lentes (Goggles) */
    val Goggles: ImageVector by lazy {
        regularIcon("Goggles") {
            stroke {
                moveTo(32f, 80f)
                horizontalLineTo(224f)
                arcTo(16f, 16f, 0f, false, true, 240f, 96f)
                verticalLineTo(168f)
                arcTo(16f, 16f, 0f, false, true, 224f, 184f)
                horizontalLineTo(168f)
                lineTo(144f, 152f)
                horizontalLineTo(112f)
                lineTo(88f, 184f)
                horizontalLineTo(32f)
                arcTo(16f, 16f, 0f, false, true, 16f, 168f)
                verticalLineTo(96f)
                arcTo(16f, 16f, 0f, false, true, 32f, 80f)
                close()
                circle(76f, 128f, 20f)
                circle(180f, 128f, 20f)
            }
        }
    }

    /** Controle Bluetooth (GameController) */
    val GameController: ImageVector by lazy {
        regularIcon("GameController") {
            stroke {
                roundRect(24f, 64f, 232f, 192f, 24f)
                moveTo(64f, 128f); lineTo(112f, 128f)
                moveTo(88f, 104f); lineTo(88f, 152f)
            }
            fill {
                circle(176f, 112f, 12f)
                circle(156f, 144f, 12f)
            }
        }
    }

    /** Editar (PencilSimple) */
    val PencilSimple: ImageVector by lazy {
        regularIcon("PencilSimple") {
            stroke {
                moveTo(92.69f, 216f)
                horizontalLineTo(48f)
                arcTo(8f, 8f, 0f, false, true, 40f, 208f)
                verticalLineTo(163.31f)
                arcTo(8f, 8f, 0f, false, true, 42.34f, 157.66f)
                lineTo(165.66f, 34.34f)
                arcTo(8f, 8f, 0f, false, true, 177f, 34.34f)
                lineTo(221.66f, 79f)
                arcTo(8f, 8f, 0f, false, true, 221.66f, 90.34f)
                lineTo(98.34f, 213.66f)
                arcTo(8f, 8f, 0f, false, true, 92.69f, 216f)
                close()
                moveTo(136f, 64f); lineTo(192f, 120f)
            }
        }
    }

    /** Excluir (Trash) */
    val Trash: ImageVector by lazy {
        regularIcon("Trash") {
            stroke {
                moveTo(40f, 56f); lineTo(216f, 56f)
                moveTo(104f, 104f); lineTo(104f, 168f)
                moveTo(152f, 104f); lineTo(152f, 168f)
                moveTo(200f, 56f); lineTo(200f, 208f)
                arcTo(8f, 8f, 0f, false, true, 192f, 216f)
                horizontalLineTo(64f)
                arcTo(8f, 8f, 0f, false, true, 56f, 208f)
                verticalLineTo(56f)
                moveTo(168f, 56f); verticalLineTo(40f)
                arcTo(16f, 16f, 0f, false, false, 152f, 24f)
                horizontalLineTo(104f)
                arcTo(16f, 16f, 0f, false, false, 88f, 40f)
                verticalLineTo(56f)
            }
        }
    }

    /** Menu de ações (DotsThreeVertical) */
    val DotsThreeVertical: ImageVector by lazy {
        regularIcon("DotsThreeVertical") {
            fill {
                circle(128f, 60f, 14f)
                circle(128f, 128f, 14f)
                circle(128f, 196f, 14f)
            }
        }
    }

    /** Erro / Alerta (WarningCircle) */
    val WarningCircle: ImageVector by lazy {
        regularIcon("WarningCircle") {
            stroke {
                circle(128f, 128f, 96f)
                moveTo(128f, 80f); lineTo(128f, 136f)
            }
            fill {
                circle(128f, 172f, 12f)
            }
        }
    }

    /** Sucesso / Concluído (CheckCircle) */
    val CheckCircle: ImageVector by lazy {
        regularIcon("CheckCircle") {
            stroke {
                circle(128f, 128f, 96f)
                moveTo(88f, 132f); lineTo(116f, 160f); lineTo(172f, 100f)
            }
        }
    }

    /** Recarregar / Tentar novamente (ArrowsClockwise) */
    val ArrowsClockwise: ImageVector by lazy {
        regularIcon("ArrowsClockwise") {
            stroke {
                moveTo(176f, 96f); lineTo(224f, 96f); lineTo(224f, 48f)
                moveTo(212f, 96f)
                arcTo(88f, 88f, 0f, true, false, 200f, 176f)
            }
        }
    }

    /** Subir pasta (ArrowBendLeftUp) */
    val ArrowBendLeftUp: ImageVector by lazy {
        regularIcon("ArrowBendLeftUp") {
            stroke {
                moveTo(40f, 104f); lineTo(88f, 56f); lineTo(136f, 104f)
                moveTo(200f, 200f); horizontalLineTo(120f)
                arcTo(32f, 32f, 0f, false, true, 88f, 168f)
                verticalLineTo(56f)
            }
        }
    }
}
