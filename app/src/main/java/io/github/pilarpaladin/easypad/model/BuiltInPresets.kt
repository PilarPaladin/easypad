package io.github.pilarpaladin.easypad.model

object BuiltInPresets {
    private fun faceCluster(
        south: String,
        east: String,
        north: String,
        west: String,
        cx: Float = 0.84f,
        cy: Float = 0.48f,
        size: Float = 0.32f
    ) = ControlElement.Cluster(
        id = "face_cluster",
        cx = cx,
        cy = cy,
        width = size,
        height = size,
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
        shareLabel: String = "Share",
        cx: Float = 0.50f,
        cy: Float = 0.32f,
        width: Float = 0.30f,
        height: Float = 0.22f
    ) = ControlElement.Cluster(
        id = "center_cluster",
        cx = cx,
        cy = cy,
        width = width,
        height = height,
        members = listOf(
            ClusterMember(GamepadButton.BACK, backLabel, -0.36f, -0.14f, 0.17f),
            ClusterMember(GamepadButton.GUIDE, guideLabel, 0f, -0.14f, 0.26f),
            ClusterMember(GamepadButton.START, startLabel, 0.36f, -0.14f, 0.17f),
            ClusterMember(GamepadButton.SHARE, shareLabel, 0f, 0.32f, 0.17f)
        )
    )

    private fun buildStandardControls(
        ltLabel: String,
        rtLabel: String,
        l1Label: String,
        r1Label: String,
        symmetricalSticks: Boolean,
        centerCluster: ControlElement.Cluster,
        faceCluster: ControlElement.Cluster
    ): List<ControlElement> {
        val leftStick = if (symmetricalSticks) {
            ControlElement.Stick("ls", 0.325f, 0.78f, 0.235f, 0.235f, StickSide.LEFT, throwRadius = 0.125f)
        } else {
            ControlElement.Stick("ls", 0.16f, 0.48f, 0.235f, 0.235f, StickSide.LEFT, throwRadius = 0.125f)
        }
        val dpad = if (symmetricalSticks) {
            ControlElement.Dpad("dpad", 0.16f, 0.48f, 0.235f, 0.235f)
        } else {
            ControlElement.Dpad("dpad", 0.325f, 0.78f, 0.22f, 0.22f)
        }
        val rightStick = ControlElement.Stick(
            id = "rs",
            cx = 0.675f,
            cy = 0.78f,
            width = 0.235f,
            height = 0.235f,
            side = StickSide.RIGHT,
            throwRadius = 0.125f
        )

        return listOf(
            ControlElement.Trigger("lt", 0.12f, 0.12f, 0.19f, 0.105f, TriggerSide.LEFT, ltLabel),
            ControlElement.Trigger("rt", 0.88f, 0.12f, 0.19f, 0.105f, TriggerSide.RIGHT, rtLabel),
            ControlElement.Button("l1", 0.12f, 0.255f, 0.19f, 0.095f, GamepadButton.L1, l1Label, isRectangular = true),
            ControlElement.Button("r1", 0.88f, 0.255f, 0.19f, 0.095f, GamepadButton.R1, r1Label, isRectangular = true),
            leftStick,
            dpad,
            rightStick,
            ControlElement.Button("l3", 0.11f, 0.83f, 0.105f, 0.105f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.89f, 0.83f, 0.105f, 0.105f, GamepadButton.R3, "R3"),
            centerCluster,
            faceCluster
        )
    }

    /** Clean neutral shapes layout for distraction-free custom theming. */
    val DEFAULT = GamepadLayout(
        id = "preset_default",
        name = "Default (Neutral)",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.MINIMAL_TEXT,
        theme = LayoutTheme.DEFAULT,
        renderMode = RenderMode.THEMED_SHAPES,
        artPack = ConsoleArtPack.NONE,
        useIconicFaceColors = false,
        controls = buildStandardControls(
            ltLabel = "L2",
            rtLabel = "R2",
            l1Label = "L1",
            r1Label = "R1",
            symmetricalSticks = false,
            centerCluster = centerCluster(backLabel = "Back", guideLabel = "Home", startLabel = "Start"),
            faceCluster = faceCluster(south = "A", east = "B", north = "Y", west = "X")
        )
    )

    val XBOX = GamepadLayout(
        id = "preset_xbox",
        name = "Xbox",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.XBOX,
        theme = LayoutTheme.XBOX_GREEN,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.XBOX,
        useIconicFaceColors = true,
        controls = buildStandardControls(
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
        name = "PS5",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.PLAYSTATION,
        theme = LayoutTheme.PLAYSTATION_BLUE,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.PLAYSTATION,
        useIconicFaceColors = true,
        controls = buildStandardControls(
            ltLabel = "L2",
            rtLabel = "R2",
            l1Label = "L1",
            r1Label = "R1",
            symmetricalSticks = true,
            centerCluster = centerCluster(backLabel = "Create", guideLabel = "PS", startLabel = "Options"),
            faceCluster = faceCluster(south = "✕", east = "○", north = "△", west = "□")
        )
    )

    val SWITCH_PRO = GamepadLayout(
        id = "preset_nintendo",
        name = "Switch Pro",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.NINTENDO,
        theme = LayoutTheme.NINTENDO_CRIMSON,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.SWITCH,
        useIconicFaceColors = false,
        controls = buildStandardControls(
            ltLabel = "ZL",
            rtLabel = "ZR",
            l1Label = "L",
            r1Label = "R",
            symmetricalSticks = false,
            centerCluster = centerCluster(backLabel = "−", guideLabel = "Home", startLabel = "+", shareLabel = "Cap"),
            faceCluster = faceCluster(south = "B", east = "A", north = "X", west = "Y")
        )
    )

    /** Backwards-compatible alias for Switch Pro. */
    val NINTENDO: GamepadLayout = SWITCH_PRO

    val SWITCH_2 = GamepadLayout(
        id = "preset_switch_2",
        name = "Switch 2",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.NINTENDO,
        theme = LayoutTheme.CYAN_SLATE,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.SWITCH_2,
        useIconicFaceColors = false,
        controls = buildStandardControls(
            ltLabel = "ZL",
            rtLabel = "ZR",
            l1Label = "L",
            r1Label = "R",
            symmetricalSticks = false,
            centerCluster = centerCluster(backLabel = "−", guideLabel = "Home", startLabel = "+", shareLabel = "C"),
            faceCluster = faceCluster(south = "B", east = "A", north = "X", west = "Y")
        )
    )

    /** Authentic Steam Deck handheld layout: high symmetrical inner sticks flanked by outer D-pad & ABXY. */
    val STEAM_DECK = GamepadLayout(
        id = "preset_steam_deck",
        name = "Steam Deck",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.XBOX,
        theme = LayoutTheme.CYAN_SLATE,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.STEAM_DECK,
        useIconicFaceColors = false,
        controls = listOf(
            ControlElement.Trigger("lt", 0.12f, 0.12f, 0.18f, 0.10f, TriggerSide.LEFT, "L2"),
            ControlElement.Trigger("rt", 0.88f, 0.12f, 0.18f, 0.10f, TriggerSide.RIGHT, "R2"),
            ControlElement.Button("l1", 0.12f, 0.245f, 0.18f, 0.095f, GamepadButton.L1, "L1", isRectangular = true),
            ControlElement.Button("r1", 0.88f, 0.245f, 0.18f, 0.095f, GamepadButton.R1, "R1", isRectangular = true),
            ControlElement.Dpad("dpad", 0.115f, 0.51f, 0.21f, 0.21f),
            ControlElement.Stick("ls", 0.275f, 0.54f, 0.22f, 0.22f, StickSide.LEFT, throwRadius = 0.12f),
            ControlElement.Stick("rs", 0.725f, 0.54f, 0.22f, 0.22f, StickSide.RIGHT, throwRadius = 0.12f),
            ControlElement.Button("l3", 0.275f, 0.80f, 0.105f, 0.105f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.725f, 0.80f, 0.105f, 0.105f, GamepadButton.R3, "R3"),
            centerCluster(backLabel = "View", guideLabel = "Steam", startLabel = "Menu", shareLabel = "•••", cx = 0.50f, cy = 0.30f, width = 0.28f, height = 0.20f),
            faceCluster(south = "A", east = "B", north = "Y", west = "X", cx = 0.885f, cy = 0.51f, size = 0.29f)
        )
    )

    /** Authentic Wii U Pro layout: twin symmetrical upper sticks above lower D-pad and ABXY. */
    val WII_U = GamepadLayout(
        id = "preset_wii_u",
        name = "Wii U Pro",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.NINTENDO,
        theme = LayoutTheme.CYAN_SLATE,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.WII_U,
        useIconicFaceColors = false,
        controls = listOf(
            ControlElement.Trigger("lt", 0.12f, 0.12f, 0.19f, 0.10f, TriggerSide.LEFT, "ZL"),
            ControlElement.Trigger("rt", 0.88f, 0.12f, 0.19f, 0.10f, TriggerSide.RIGHT, "ZR"),
            ControlElement.Button("l1", 0.12f, 0.25f, 0.19f, 0.095f, GamepadButton.L1, "L", isRectangular = true),
            ControlElement.Button("r1", 0.88f, 0.25f, 0.19f, 0.095f, GamepadButton.R1, "R", isRectangular = true),
            ControlElement.Stick("ls", 0.165f, 0.47f, 0.24f, 0.24f, StickSide.LEFT, throwRadius = 0.125f),
            ControlElement.Stick("rs", 0.835f, 0.47f, 0.24f, 0.24f, StickSide.RIGHT, throwRadius = 0.125f),
            ControlElement.Dpad("dpad", 0.315f, 0.76f, 0.22f, 0.22f),
            ControlElement.Button("l3", 0.11f, 0.83f, 0.105f, 0.105f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.89f, 0.83f, 0.105f, 0.105f, GamepadButton.R3, "R3"),
            centerCluster(backLabel = "−", guideLabel = "Home", startLabel = "+", cx = 0.50f, cy = 0.32f, width = 0.29f, height = 0.21f),
            faceCluster(south = "B", east = "A", north = "X", west = "Y", cx = 0.685f, cy = 0.76f, size = 0.31f)
        )
    )

    /** Authentic GameCube layout: prominent emerald A, smaller red B, kidney X/Y, silver L/R, purple Z, octagonal LS & yellow C-stick. */
    val GAMECUBE = GamepadLayout(
        id = "preset_gamecube",
        name = "GameCube",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.NINTENDO,
        theme = LayoutTheme.VIOLET_DARK,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.GAMECUBE,
        useIconicFaceColors = true,
        controls = listOf(
            ControlElement.Trigger("lt", 0.12f, 0.12f, 0.19f, 0.105f, TriggerSide.LEFT, "L"),
            ControlElement.Trigger("rt", 0.88f, 0.12f, 0.19f, 0.105f, TriggerSide.RIGHT, "R"),
            ControlElement.Button("l1", 0.12f, 0.255f, 0.18f, 0.095f, GamepadButton.L1, "L1", isRectangular = true),
            ControlElement.Button("r1", 0.88f, 0.255f, 0.18f, 0.095f, GamepadButton.R1, "Z", isRectangular = true),
            ControlElement.Stick("ls", 0.16f, 0.48f, 0.235f, 0.235f, StickSide.LEFT, throwRadius = 0.125f),
            ControlElement.Dpad("dpad", 0.325f, 0.78f, 0.21f, 0.21f),
            ControlElement.Stick("rs", 0.675f, 0.78f, 0.21f, 0.21f, StickSide.RIGHT, throwRadius = 0.115f),
            ControlElement.Button("l3", 0.11f, 0.83f, 0.105f, 0.105f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.89f, 0.83f, 0.105f, 0.105f, GamepadButton.R3, "R3"),
            centerCluster(backLabel = "Back", guideLabel = "Home", startLabel = "Start", shareLabel = "Share"),
            ControlElement.Cluster(
                id = "face_cluster",
                cx = 0.84f,
                cy = 0.48f,
                width = 0.32f,
                height = 0.32f,
                members = listOf(
                    ClusterMember(GamepadButton.SOUTH, "A", 0.00f, 0.04f, 0.22f),   // Large center-green A (Bit 0)
                    ClusterMember(GamepadButton.EAST, "B", -0.33f, 0.28f, 0.145f),  // Smaller red B down-left (Bit 1)
                    ClusterMember(GamepadButton.NORTH, "X", 0.35f, 0.02f, 0.165f),  // Kidney X right of A (Bit 3 / BTN_X)
                    ClusterMember(GamepadButton.WEST, "Y", -0.02f, -0.33f, 0.165f)  // Kidney Y above A (Bit 4 / BTN_Y)
                )
            )
        )
    )

    val ALL: List<GamepadLayout> = listOf(
        DEFAULT,
        XBOX,
        PLAYSTATION,
        SWITCH_PRO,
        SWITCH_2,
        STEAM_DECK,
        WII_U,
        GAMECUBE
    )
}

