package io.github.pilarpaladin.easypad.model

object BuiltInPresets {
    private fun faceCluster(south: String, east: String, north: String, west: String) =
        ControlElement.Cluster(
            id = "face_cluster",
            cx = 0.84f,
            cy = 0.54f,
            width = 0.34f,
            height = 0.34f,
            members = listOf(
                ClusterMember(GamepadButton.SOUTH, south, 0f, 0.32f, 0.17f),
                ClusterMember(GamepadButton.EAST, east, 0.32f, 0f, 0.17f),
                ClusterMember(GamepadButton.NORTH, north, 0f, -0.32f, 0.17f),
                ClusterMember(GamepadButton.WEST, west, -0.32f, 0f, 0.17f)
            )
        )

    private fun commonControls(faceCluster: ControlElement.Cluster): List<ControlElement> = listOf(
        ControlElement.Trigger("lt", 0.12f, 0.14f, 0.18f, 0.11f, TriggerSide.LEFT, "L2"),
        ControlElement.Trigger("rt", 0.88f, 0.14f, 0.18f, 0.11f, TriggerSide.RIGHT, "R2"),
        ControlElement.Button("l1", 0.12f, 0.28f, 0.18f, 0.10f, GamepadButton.L1, "L1"),
        ControlElement.Button("r1", 0.88f, 0.28f, 0.18f, 0.10f, GamepadButton.R1, "R1"),
        ControlElement.Stick("ls", 0.18f, 0.56f, 0.24f, 0.24f, StickSide.LEFT),
        ControlElement.Dpad("dpad", 0.32f, 0.78f, 0.24f, 0.24f),
        ControlElement.Stick("rs", 0.68f, 0.78f, 0.24f, 0.24f, StickSide.RIGHT),
        ControlElement.Cluster(
            id = "center_trio",
            cx = 0.50f,
            cy = 0.30f,
            width = 0.26f,
            height = 0.10f,
            members = listOf(
                ClusterMember(GamepadButton.BACK, "Back", -0.34f, 0f, 0.16f),
                ClusterMember(GamepadButton.GUIDE, "Home", 0f, 0f, 0.18f),
                ClusterMember(GamepadButton.START, "Start", 0.34f, 0f, 0.16f)
            )
        ),
        faceCluster
    )

    val XBOX = GamepadLayout(
        id = "preset_xbox",
        name = "Xbox",
        isBuiltIn = true,
        controls = commonControls(faceCluster("A", "B", "Y", "X"))
    )

    val PLAYSTATION = GamepadLayout(
        id = "preset_playstation",
        name = "PlayStation",
        isBuiltIn = true,
        controls = commonControls(faceCluster("✕", "○", "△", "□"))
    )

    val NINTENDO = GamepadLayout(
        id = "preset_nintendo",
        name = "Nintendo",
        isBuiltIn = true,
        controls = commonControls(faceCluster("B", "A", "X", "Y"))
    )

    val ALL: List<GamepadLayout> = listOf(XBOX, PLAYSTATION, NINTENDO)
}
