package com.orbitdlc.client.module.movement;

import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;

public final class Sprint extends Module {
    public static final Sprint INSTANCE = new Sprint();

    private Sprint() {
        super("sprint", Category.MOVEMENT);
    }

    @Override public String description() {
        return "Automatically starts sprinting whenever vanilla movement allows it.";
    }
}