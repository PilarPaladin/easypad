package io.github.pilarpaladin.easypad.model

object BuiltInPresets {
    private fun faceCluster(
        south: String,
        east: String,
        north: String,
        west: String,
        cx: Float = 0.855f,
        cy: Float = 0.505f,
        size: Float = 0.415f
    ) = ControlElement.Cluster(
        id = "face_cluster",
        cx = cx,
        cy = cy,
        width = size,
        height = size,
        members = listOf(
            ClusterMember(GamepadButton.SOUTH, south, 0f, 0.31f, 0.185f),
            ClusterMember(GamepadButton.EAST, east, 0.31f, 0f, 0.185f),
            // Linux/Android HID aliases: Bit 4 (WEST / BTN_Y) = top, Bit 3 (NORTH / BTN_X) = left
            ClusterMember(GamepadButton.WEST, north, 0f, -0.31f, 0.185f),
            ClusterMember(GamepadButton.NORTH, west, -0.31f, 0f, 0.185f)
        )
    )

    private fun psFaceCluster(
        cx: Float = 0.855f,
        cy: Float = 0.485f,
        size: Float = 0.420f
    ) = ControlElement.Cluster(
        id = "face_cluster",
        cx = cx,
        cy = cy,
        width = size,
        height = size,
        members = listOf(
            // Wider DualSense diamond spacing (open center, crisp symbol separation)
            ClusterMember(GamepadButton.SOUTH, "✕", 0f, 0.335f, 0.175f),
            ClusterMember(GamepadButton.EAST, "○", 0.335f, 0f, 0.175f),
            ClusterMember(GamepadButton.WEST, "△", 0f, -0.335f, 0.175f),
            ClusterMember(GamepadButton.NORTH, "□", -0.335f, 0f, 0.175f)
        )
    )

    /**
     * Separate, independently movable/resizable top-centre controls (not grouped in a cluster).
     */
    private fun xboxCenterButtons(
        backLabel: String,
        guideLabel: String,
        startLabel: String,
        shareLabel: String = "Share"
    ): List<ControlElement> = listOf(
        ControlElement.Button("guide", 0.50f, 0.21f, 0.135f, 0.135f, GamepadButton.GUIDE, guideLabel),
        ControlElement.Button("back", 0.400f, 0.335f, 0.105f, 0.105f, GamepadButton.BACK, backLabel),
        ControlElement.Button("start", 0.600f, 0.335f, 0.105f, 0.105f, GamepadButton.START, startLabel),
        ControlElement.Button("share", 0.50f, 0.440f, 0.100f, 0.100f, GamepadButton.SHARE, shareLabel)
    )

    /** Authentic DualSense center layout: Create & Options flanking upper center, PS button below between sticks, Share/Mic below PS. */
    private fun psCenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.345f, 0.255f, 0.078f, 0.112f, GamepadButton.BACK, "Create", isRectangular = true),
        ControlElement.Button("start", 0.655f, 0.255f, 0.078f, 0.112f, GamepadButton.START, "Options", isRectangular = true),
        ControlElement.Button("guide", 0.50f, 0.655f, 0.132f, 0.132f, GamepadButton.GUIDE, "PS"),
        ControlElement.Button("share", 0.50f, 0.840f, 0.095f, 0.095f, GamepadButton.SHARE, "Share")
    )

    /** Authentic Switch Pro layout: - / + flanking upper-center, Capture lower-left and Home lower-right beneath. */
    private fun switchProCenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.385f, 0.245f, 0.100f, 0.100f, GamepadButton.BACK, "−"),
        ControlElement.Button("start", 0.615f, 0.245f, 0.100f, 0.100f, GamepadButton.START, "+"),
        ControlElement.Button("share", 0.425f, 0.405f, 0.102f, 0.102f, GamepadButton.SHARE, "Cap"),
        ControlElement.Button("guide", 0.575f, 0.405f, 0.122f, 0.122f, GamepadButton.GUIDE, "Home")
    )

    /** Authentic Switch 2 Pro layout: - / + flanking upper-center, Home lower-left-center and C-button lower-right. */
    private fun switch2CenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.385f, 0.245f, 0.100f, 0.100f, GamepadButton.BACK, "−"),
        ControlElement.Button("start", 0.615f, 0.245f, 0.100f, 0.100f, GamepadButton.START, "+"),
        ControlElement.Button("guide", 0.430f, 0.405f, 0.122f, 0.122f, GamepadButton.GUIDE, "Home"),
        ControlElement.Button("share", 0.570f, 0.405f, 0.102f, 0.102f, GamepadButton.SHARE, "C")
    )

    /** Authentic Steam Deck layout: View & Menu upper-flanking above sticks, STEAM & ••• lower-flanking. */
    private fun steamDeckCenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.300f, 0.220f, 0.100f, 0.100f, GamepadButton.BACK, "View"),
        ControlElement.Button("start", 0.700f, 0.220f, 0.100f, 0.100f, GamepadButton.START, "Menu"),
        ControlElement.Button("guide", 0.420f, 0.820f, 0.118f, 0.118f, GamepadButton.GUIDE, "Steam"),
        ControlElement.Button("share", 0.580f, 0.820f, 0.105f, 0.105f, GamepadButton.SHARE, "•••")
    )

    private fun wiiUCenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.395f, 0.335f, 0.102f, 0.102f, GamepadButton.BACK, "−"),
        ControlElement.Button("guide", 0.50f, 0.335f, 0.128f, 0.128f, GamepadButton.GUIDE, "Home"),
        ControlElement.Button("start", 0.605f, 0.335f, 0.102f, 0.102f, GamepadButton.START, "+"),
        ControlElement.Button("share", 0.50f, 0.480f, 0.098f, 0.098f, GamepadButton.SHARE, "Share")
    )

    private fun gameCubeCenterButtons(): List<ControlElement> = listOf(
        ControlElement.Button("back", 0.395f, 0.335f, 0.096f, 0.096f, GamepadButton.BACK, "Back"),
        ControlElement.Button("start", 0.50f, 0.335f, 0.122f, 0.122f, GamepadButton.START, "Start"),
        ControlElement.Button("guide", 0.605f, 0.335f, 0.110f, 0.110f, GamepadButton.GUIDE, "Home"),
        ControlElement.Button("share", 0.50f, 0.485f, 0.096f, 0.096f, GamepadButton.SHARE, "Share")
    )

    private fun buildStandardControls(
        ltLabel: String,
        rtLabel: String,
        l1Label: String,
        r1Label: String,
        l3Label: String = "L3",
        r3Label: String = "R3",
        symmetricalSticks: Boolean,
        centerControls: List<ControlElement>,
        faceCluster: ControlElement.Cluster
    ): List<ControlElement> {
        val leftStick = if (symmetricalSticks) {
            ControlElement.Stick("ls", 0.360f, 0.815f, 0.315f, 0.315f, StickSide.LEFT, throwRadius = 0.155f)
        } else {
            ControlElement.Stick("ls", 0.145f, 0.485f, 0.315f, 0.315f, StickSide.LEFT, throwRadius = 0.155f)
        }
        val dpad = if (symmetricalSticks) {
            ControlElement.Dpad("dpad", 0.145f, 0.495f, 0.335f, 0.335f)
        } else {
            ControlElement.Dpad("dpad", 0.355f, 0.810f, 0.305f, 0.305f)
        }
        val rightStick = ControlElement.Stick(
            id = "rs",
            cx = 0.640f,
            cy = 0.815f,
            width = 0.315f,
            height = 0.315f,
            side = StickSide.RIGHT,
            throwRadius = 0.155f
        )

        return listOf(
            ControlElement.Trigger("lt", 0.105f, 0.085f, 0.270f, 0.135f, TriggerSide.LEFT, ltLabel),
            ControlElement.Trigger("rt", 0.895f, 0.085f, 0.270f, 0.135f, TriggerSide.RIGHT, rtLabel),
            ControlElement.Button("l1", 0.105f, 0.225f, 0.270f, 0.115f, GamepadButton.L1, l1Label, isRectangular = true),
            ControlElement.Button("r1", 0.895f, 0.225f, 0.270f, 0.115f, GamepadButton.R1, r1Label, isRectangular = true),
            leftStick,
            dpad,
            rightStick,
            ControlElement.Button("l3", 0.135f, 0.860f, 0.125f, 0.125f, GamepadButton.L3, l3Label),
            ControlElement.Button("r3", 0.865f, 0.860f, 0.125f, 0.125f, GamepadButton.R3, r3Label)
        ) + centerControls + listOf(faceCluster)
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
            centerControls = xboxCenterButtons(backLabel = "Back", guideLabel = "Home", startLabel = "Start"),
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
            l3Label = "LSB",
            r3Label = "RSB",
            symmetricalSticks = false,
            centerControls = xboxCenterButtons(backLabel = "View", guideLabel = "Home", startLabel = "Menu"),
            faceCluster = faceCluster(south = "A", east = "B", north = "Y", west = "X")
        )
    )

    /** Authentic DualSense PS5 layout: larger D-pad up-left opposite PlayStation face diamond, symmetric low sticks, Create/Options flanking above PS button. */
    val PLAYSTATION = GamepadLayout(
        id = "preset_playstation",
        name = "PS5",
        isBuiltIn = true,
        glyphStyle = GlyphStyle.PLAYSTATION,
        theme = LayoutTheme.PLAYSTATION_BLUE,
        renderMode = RenderMode.CONSOLE_ART,
        artPack = ConsoleArtPack.PLAYSTATION,
        useIconicFaceColors = true,
        controls = listOf(
            ControlElement.Trigger("lt", 0.105f, 0.085f, 0.270f, 0.135f, TriggerSide.LEFT, "L2"),
            ControlElement.Trigger("rt", 0.895f, 0.085f, 0.270f, 0.135f, TriggerSide.RIGHT, "R2"),
            ControlElement.Button("l1", 0.105f, 0.225f, 0.270f, 0.115f, GamepadButton.L1, "L1", isRectangular = true),
            ControlElement.Button("r1", 0.895f, 0.225f, 0.270f, 0.115f, GamepadButton.R1, "R1", isRectangular = true),
            ControlElement.Dpad("dpad", 0.145f, 0.505f, 0.360f, 0.360f),
            ControlElement.Stick("ls", 0.365f, 0.805f, 0.310f, 0.310f, StickSide.LEFT, throwRadius = 0.155f),
            ControlElement.Stick("rs", 0.635f, 0.805f, 0.310f, 0.310f, StickSide.RIGHT, throwRadius = 0.155f),
            ControlElement.Button("l3", 0.135f, 0.865f, 0.125f, 0.125f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.865f, 0.865f, 0.125f, 0.125f, GamepadButton.R3, "R3")
        ) + psCenterButtons() + listOf(
            psFaceCluster(cx = 0.855f, cy = 0.505f, size = 0.420f)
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
            l3Label = "LSP",
            r3Label = "RSP",
            symmetricalSticks = false,
            centerControls = switchProCenterButtons(),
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
            l3Label = "LSP",
            r3Label = "RSP",
            symmetricalSticks = false,
            centerControls = switch2CenterButtons(),
            faceCluster = faceCluster(south = "B", east = "A", north = "X", west = "Y")
        )
    )

    /** Authentic Steam Deck handheld layout: high horizontal thumb line (D-pad, LS, RS, ABXY), View/Menu above sticks, Steam/••• lower-flanking. */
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
            ControlElement.Trigger("lt", 0.105f, 0.085f, 0.255f, 0.130f, TriggerSide.LEFT, "L2"),
            ControlElement.Trigger("rt", 0.895f, 0.085f, 0.255f, 0.130f, TriggerSide.RIGHT, "R2"),
            ControlElement.Button("l1", 0.105f, 0.220f, 0.255f, 0.110f, GamepadButton.L1, "L1", isRectangular = true),
            ControlElement.Button("r1", 0.895f, 0.220f, 0.255f, 0.110f, GamepadButton.R1, "R1", isRectangular = true),
            ControlElement.Dpad("dpad", 0.105f, 0.505f, 0.275f, 0.275f),
            ControlElement.Stick("ls", 0.295f, 0.505f, 0.285f, 0.285f, StickSide.LEFT, throwRadius = 0.140f),
            ControlElement.Stick("rs", 0.700f, 0.505f, 0.285f, 0.285f, StickSide.RIGHT, throwRadius = 0.140f),
            ControlElement.Button("l3", 0.295f, 0.820f, 0.118f, 0.118f, GamepadButton.L3, "L3"),
            ControlElement.Button("r3", 0.700f, 0.820f, 0.118f, 0.118f, GamepadButton.R3, "R3")
        ) + steamDeckCenterButtons() + listOf(
            faceCluster(south = "A", east = "B", north = "Y", west = "X", cx = 0.890f, cy = 0.505f, size = 0.340f)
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
            ControlElement.Trigger("lt", 0.105f, 0.085f, 0.270f, 0.130f, TriggerSide.LEFT, "ZL"),
            ControlElement.Trigger("rt", 0.895f, 0.085f, 0.270f, 0.130f, TriggerSide.RIGHT, "ZR"),
            ControlElement.Button("l1", 0.105f, 0.220f, 0.270f, 0.110f, GamepadButton.L1, "L", isRectangular = true),
            ControlElement.Button("r1", 0.895f, 0.220f, 0.270f, 0.110f, GamepadButton.R1, "R", isRectangular = true),
            ControlElement.Stick("ls", 0.145f, 0.470f, 0.315f, 0.315f, StickSide.LEFT, throwRadius = 0.155f),
            ControlElement.Stick("rs", 0.855f, 0.470f, 0.315f, 0.315f, StickSide.RIGHT, throwRadius = 0.155f),
            ControlElement.Dpad("dpad", 0.355f, 0.790f, 0.305f, 0.305f),
            ControlElement.Button("l3", 0.135f, 0.860f, 0.125f, 0.125f, GamepadButton.L3, "LSP"),
            ControlElement.Button("r3", 0.865f, 0.860f, 0.125f, 0.125f, GamepadButton.R3, "RSP")
        ) + wiiUCenterButtons() + listOf(
            faceCluster(south = "B", east = "A", north = "X", west = "Y", cx = 0.645f, cy = 0.775f, size = 0.390f)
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
            ControlElement.Trigger("lt", 0.105f, 0.085f, 0.270f, 0.135f, TriggerSide.LEFT, "L"),
            ControlElement.Trigger("rt", 0.895f, 0.085f, 0.270f, 0.135f, TriggerSide.RIGHT, "R"),
            ControlElement.Button("l1", 0.105f, 0.225f, 0.255f, 0.110f, GamepadButton.L1, "L1", isRectangular = true),
            ControlElement.Button("r1", 0.895f, 0.225f, 0.255f, 0.110f, GamepadButton.R1, "Z", isRectangular = true),
            ControlElement.Stick("ls", 0.145f, 0.485f, 0.315f, 0.315f, StickSide.LEFT, throwRadius = 0.155f),
            ControlElement.Dpad("dpad", 0.355f, 0.815f, 0.275f, 0.275f),
            ControlElement.Stick("rs", 0.645f, 0.815f, 0.270f, 0.270f, StickSide.RIGHT, throwRadius = 0.135f)
        ) + gameCubeCenterButtons() + listOf(
            ControlElement.Cluster(
                id = "face_cluster",
                cx = 0.855f,
                cy = 0.505f,
                width = 0.415f,
                height = 0.415f,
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


