package org.geysermc.hydraulic.config;

import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.transformation.ConfigurationTransformation;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.File;

public class ConfigLoader {
    private static final ConfigurationTransformation.Versioned TRANSFORMER = ConfigurationTransformation.versionedBuilder()
        .versionKey("config-version")
        .addVersion(1, ConfigurationTransformation.builder().build())
        .addVersion(2, ConfigurationTransformation.builder().build())
        .build();

    public static HydraulicConfig loadConfig(File configFile) throws ConfigurateException {
        YamlConfigurationLoader loader = createLoader(configFile);

        CommentedConfigurationNode node = loader.load();
        boolean originallyEmpty = !configFile.exists() || node.isNull();

        int currentVersion = TRANSFORMER.version(node);
        TRANSFORMER.apply(node);
        int newVersion = TRANSFORMER.version(node);

        HydraulicConfig config = node.get(HydraulicConfig.class);

        if (originallyEmpty || currentVersion != newVersion) {
            var defaults = CommentedConfigurationNode.root(loader.defaultOptions());
            defaults.set(config);
            // Add newly introduced options without losing existing or extension-specific keys.
            if (originallyEmpty) loader.save(defaults);
            else loader.save(node.mergeFrom(defaults));
        }

        return config;
    }

    private static YamlConfigurationLoader createLoader(File configFile) {
        return YamlConfigurationLoader.builder()
            .file(configFile)
            .indent(2)
            .nodeStyle(NodeStyle.BLOCK)
            .build();
    }
}