package com.autofeed;

import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.capability.FoodSlotProvider;
import com.autofeed.event.FoodSlotEvents;
import com.autofeed.network.FoodSlotPacket;
import com.autofeed.network.FoodSlotSyncPacket;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(AutoFeed.MODID)
public class AutoFeed {
    public static final String MODID = "autofeed";
    public static final String NETWORK_PROTOCOL_VERSION = "1";

    public AutoFeed(IEventBus modBus) {
        FoodSlotAttachment.ATTACHMENT_TYPES.register(modBus);
        modBus.addListener(this::registerCapabilities);
        modBus.addListener(this::registerPackets);
        NeoForge.EVENT_BUS.register(new FoodSlotEvents());
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        FoodSlotProvider.register(event);
    }

    private void registerPackets(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(NETWORK_PROTOCOL_VERSION);
        // Client -> server (insert/extract food)
        registrar.playToServer(
                FoodSlotPacket.TYPE,
                FoodSlotPacket.CODEC,
                FoodSlotPacket::handle
        );
        // Server -> client (sync food slot)
        registrar.playToClient(
                FoodSlotSyncPacket.TYPE,
                FoodSlotSyncPacket.CODEC,
                FoodSlotSyncPacket::handle
        );
    }
}
