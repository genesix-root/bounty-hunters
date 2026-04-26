package app.genesix.blocks.bountyhunter;

import java.util.UUID;

/**
 * Immutable data record for a merged bounty entry.
 */
public record BountyEntry(UUID targetUuid, String targetName, long totalAmount, int bountyCount) {
}
