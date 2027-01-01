package ch.zako.cheathunter.api;

import lombok.experimental.UtilityClass;

@UtilityClass
public class CheatHunterProvider {
    private volatile CheatHunterApi instance;

    public CheatHunterApi get() {
        CheatHunterApi api = instance;
        if (api == null) {
            throw new IllegalStateException("CheatHunter is not loaded");
        }
        return api;
    }

    public void register(CheatHunterApi api) {
        instance = api;
    }

    public void unregister() {
        instance = null;
    }
}
