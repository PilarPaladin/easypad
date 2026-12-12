package io.github.pilarpaladin.easypad.model

object BuiltInPresets {
    private fun faceCluster(south: String, east: String, north: String, west: String) =
        ControlElement.Cluster(
            id = "face_cluster",
            cx = 0.84f,
            cy = 0.50f,
            width = 0.32f,
            height = 0.32f,
            members = listOf(
                ClusterMember(GamepadButton.SOUTH, south, 0f, 0.32f, 0.17f),
                ClusterMember(GamepadButton.EAST, east, 0.32f, 0f, 0.17f),
                ClusterMember(GamepadButton.NORTH, north, 0f, -0.32f, 0.17f),
                ClusterMember(GamepadButton.WEST, west, -0.32f, 0f, 0.17f)
            )
        )

    /**
     * 4-button center cluster:
     * - Noticeably larger Home/Guide button (relRadius = 0.26 vs 0.17 for neighbors, ~1.53x larger)
     * - Back/View/- on the left, Start/Menu/+ on the right
     * - Share (Bit 15 / Button 16) centered directly underneath Home/Guide
     */
    private fun centerCluster(
        backLabel: String,
        guideLabel: String,
        startLabel: String,
        shareLabel: String = "Share"
    ) = ControlElement.Cluster(
        id = "center_cluster",
        cx = 0.50f,
        cy = 0.31f,
        width = 0.30f,
        height = 0.22f,
        members = listOf(
            ClusterMember(GamepadButton.BACK, backLabel, -0.36f, -0.14f, 0.17f),
            ClusterMember(GamepadButton.GUIDE, guideLabel, 0f, -0.14f, 0.26f),
            ClusterMember(GamepadButton.START, startLabel, 0.36f, -0.14f, 0.17f),
            ClusterMember(GamepadButton.SHARE, shareLabel, 0f, 0.32f, 0.17f)
        )
    )

    private fun buildControls(
        ltLabel: String,
        rtLabel: String,
        l1Label: String,
        r1Label: String,
        symmetricalSticks: Boolean,
        centerCluster: ControlElement.Cluster,
        faceCluster: ControlElement.Cluster
    ): List<ControlElement> {
        val leftStick = if (symmetricalSticks) {
            ControlElement.Stick("ls", 0.33f, 0.77f, 0.24f, 0.24f, StickSide.LEFT)
        } else {
            ControlElement.Stick("ls", 0.17f, 0.50f, 0.24f, 0.24f, StickSide.LEFT)
        }
        val dpad = if (symmetricalSticks) {
            ControlElement.Dpad("dpad", 0.17f, 0.50f, 0.24f, 0.24f)
        } else {
            ControlElement.Dpad("dpad", 0.31f, 0.77f, 0.22f, 0.22f)
        }
        val rightStick = ControlElement.Stick(
            id = "rs",
            cx = if (symmetricalSticks) 0.67f else 0.69f,
            cy = 0.77f,
            width = 0.24f,
            height = 0.24f,
            side = StickSide.RIGHT
        )

        return listOf(
            ControlElement.Trigger("lt", 0.12f, 0.13f, 0.18f, 0.11f, TriggerSide.LEFT, ltLabel),
            ControlElement.Trigger("rt", 0.88f, 0.13f, 0.18f, 0.11f, TriggerSide.RIGHT, rtLabel),
            ControlElement.Button("l1", 0.12f, 0.27f, 0.18f, 0.10f, GamepadButton.L1, l1Label),
            ControlElement.Button("r1", 0.88f, 0.27f, 0.18f, 0.10f, GamepadButton.R1, r1Label),
            leftStick,
            dpad,
            rightStick,
            ControlElement.Button("l3", 0.12f, 0.83f, 0.10f, 0.10f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.88f, 0.83f, 0.10f, 0.10f, GamepadButton.R3, "R3"),
            centerCluster,
            faceCluster
        )
    }

    val XBOX = GamepadLayout(
        id = "preset_xbox",
        name = "Xbox",
        isBuiltIn = true,
        controls = buildControls(
            ltLabel = "LT",
            rtLabel = "RT",
            l1Label = "LB",
            r1Label = "RB",
            symmetricalSticks = false,
            centerCluster = centerCluster(backLabel = "View", guideLabel = "Home", startLabel = "Menu"),
            faceCluster = faceCluster(south = "A", east = "B", north = "Y", west = "X")
        )
    )

    val PLAYSTATION = GamepadLayout(
        id = "preset_playstation",
        name = "PlayStation",
        isBuiltIn = true,
        controls = buildControls(
            ltLabel = "L2",
            rtLabel = "R2",
            l1Label = "L1",
            r1Label = "R1",
            symmetricalSticks = true,
            centerCluster = centerCluster(backLabel = "Create", guideLabel = "PS", startLabel = "Options"),
            faceCluster = faceCluster(south = "✕", east = "○", north = "△", west = "□")
        )
    )

    val NINTENDO = GamepadLayout(
        id = "preset_nintendo",
        name = "Nintendo",
        isBuiltIn = true,
        controls = buildControls(
            ltLabel = "ZL",
            rtLabel = "ZR",
            l1Label = "L",
            r1Label = "R",
            symmetricalSticks = false,
            centerCluster = centerCluster(backLabel = "−", guideLabel = "Home", startLabel = "+"),
            faceCluster = faceCluster(south = "B", east = "A", north = "X", west = "Y")
        )
    )

    val ALL: List<GamepadLayout> = listOf(XBOX, PLAYSTATION, NINTENDO)
}
