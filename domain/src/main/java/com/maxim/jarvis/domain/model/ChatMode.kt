package com.maxim.jarvis.domain.model

/**
 * Operational interaction modes that tailor MAXIM's system instructions, UI behavior,
 * and model routing strategy.
 */
enum class ChatMode(
    val storageKey: String,
    val displayName: String,
    val description: String,
) {
    General(
        storageKey = "general",
        displayName = "General",
        description = "Balanced everyday assistant for conversation, planning, and Q&A.",
    ),
    Coding(
        storageKey = "coding",
        displayName = "Coding",
        description = "Software engineering mode optimized for code, architecture, and debugging.",
    ),
    Research(
        storageKey = "research",
        displayName = "Research",
        description = "Deep synthesis mode with structured citations, comparisons, and analysis.",
    ),
    Reasoning(
        storageKey = "reasoning",
        displayName = "Reasoning",
        description = "Step-by-step analytical reasoning for complex logic, math, and strategy.",
    ),
    Agent(
        storageKey = "agent",
        displayName = "Agent",
        description = "Autonomous multi-step task planning and tool execution mode.",
    ),
    Voice(
        storageKey = "voice",
        displayName = "Voice",
        description = "Low-latency conversational mode tailored for natural spoken responses.",
    );

    /**
     * Maps this chat mode to the preferred [TaskType] for intelligent model routing.
     */
    fun toTaskType(): TaskType = when (this) {
        General -> TaskType.General
        Coding -> TaskType.Coding
        Research -> TaskType.Research
        Reasoning -> TaskType.Reasoning
        Agent -> TaskType.Agent
        Voice -> TaskType.Fast
    }

    companion object {
        fun fromStorageKey(key: String?): ChatMode =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: General
    }
}
