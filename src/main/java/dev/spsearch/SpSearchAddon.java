package dev.spsearch;

import dev.spsearch.modules.SpawnerSearch;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class SpSearchAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("SpSearch");

    @Override
    public void onInitialize() {
        Modules.get().add(new SpawnerSearch());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "dev.spsearch";
    }
}
