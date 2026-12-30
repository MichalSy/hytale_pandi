package pandi.railway;

import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;

import java.util.HashMap;
import java.util.Map;

/** Client presentation only. Never change the asset shared by other entities or the saved model ID. */
final class RailwayModels {
    private RailwayModels() {}

    static Model withAnimations(Model m, String path, String texture, Map<String, ModelAsset.AnimationSet> additions) {
        var sets = new HashMap<>(m.getAnimationSetMap());
        sets.putAll(additions);
        return new Model(m.getModelAssetId(), m.getScale(), m.getRandomAttachmentIds(),
                m.getConditionalAttachmentIds(), m.getAttachments(), m.getBoundingBox(),
                path, texture, m.getGradientSet(), m.getGradientId(),
                m.getEyeHeight(), m.getCrouchOffset(), m.getSittingOffset(), m.getSleepingOffset(),
                Map.copyOf(sets), m.getCamera(), m.getLight(), m.getParticles(), m.getTrails(),
                m.getBlockCollisionEffects(), m.getPhysicsValues(), m.getDetailBoxes(),
                m.getPhobia(), m.getPhobiaModelAssetId());
    }
}
