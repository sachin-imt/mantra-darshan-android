package com.mantradarshan.app;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(MantraSpeechPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
