package io.github.pilarpaladin.easypad.model

object BuiltInPresets {
    private fun faceCluster(south: String, east: String, north: String, west: String) =
        ControlElement.Cluster(
            id = "face_cluster",
            cx = 0.835f,
            cy = 0.49f,
            width = 0.34f,
            height = 0.34f,
            members = listOf(
                ClusterMember(GamepadButton.SOUTH, south, 0f, 0.32f, 0.17f),
                ClusterMember(GamepadButton.EAST, east, 0.32f, 0f, 0.17f),
                // Linux/Android HID aliases: Bit 4 (WEST / BTN_Y) = top, Bit 3 (NORTH / BTN_X) = left
                ClusterMember(GamepadButton.WEST, north, 0f, -0.32f, 0.17f),
                ClusterMember(GamepadButton.NORTH, west, -0.32f, 0f, 0.17f)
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
        cy = 0.32f,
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
            ControlElement.Stick("ls", 0.33f, 0.76f, 0.25f, 0.25f, StickSide.LEFT, throwRadius = 0.125f)
        } else {
            ControlElement.Stick("ls", 0.165f, 0.49f, 0.25f, 0.25f, StickSide.LEFT, throwRadius = 0.125f)
        }
        val dpad = if (symmetricalSticks) {
            ControlElement.Dpad("dpad", 0.165f, 0.49f, 0.25f, 0.25f)
        } else {
            ControlElement.Dpad("dpad", 0.31f, 0.76f, 0.23f, 0.23f)
        }
        val rightStick = ControlElement.Stick(
            id = "rs",
            cx = if (symmetricalSticks) 0.67f else 0.69f,
            cy = 0.76f,
            width = 0.25f,
            height = 0.25f,
            side = StickSide.RIGHT,
            throwRadius = 0.125f
        )

        return listOf(
            ControlElement.Trigger("lt", 0.12f, 0.13f, 0.19f, 0.11f, TriggerSide.LEFT, ltLabel),
            ControlElement.Trigger("rt", 0.88f, 0.13f, 0.19f, 0.11f, TriggerSide.RIGHT, rtLabel),
            ControlElement.Button("l1", 0.12f, 0.27f, 0.19f, 0.10f, GamepadButton.L1, l1Label),
            ControlElement.Button("r1", 0.88f, 0.27f, 0.19f, 0.10f, GamepadButton.R1, r1Label),
            leftStick,
            dpad,
            rightStick,
            ControlElement.Button("l3", 0.11f, 0.83f, 0.105f, 0.105f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.89f, 0.83f, 0.105f, 0.105f, GamepadButton.R3, "R3"),
            centerCluster,
            faceCluster
        )
    }

    val XBOX = GamepadLayout(
        id = "preset_xbox",
        name = "Xbox",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.XBOX,
        theme = LayoutTheme.XBOX_GREEN,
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
        glyphStyle = GlyphStyle.PLAYSTATION,
        theme = LayoutTheme.PLAYSTATION_BLUE,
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
        glyphStyle = GlyphStyle.NINTENDO,
        theme = LayoutTheme.NINTENDO_CRIMSON,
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
