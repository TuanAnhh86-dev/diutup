package com.halo.build;
import java.lang.instrument.Instrumentation;
public class JavaVersionAgent {
    public static void premain(String agentArgs, Instrumentation inst) {
        String ver = System.getProperty("java.version");
        if (ver != null && ver.startsWith("25")) {
            System.setProperty("java.version", "21.0.2");
        }
    }
}
