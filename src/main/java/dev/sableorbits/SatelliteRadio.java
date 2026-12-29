package dev.sableorbits;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.network.Packet;
import dan200.computercraft.api.network.PacketNetwork;
import dan200.computercraft.api.network.PacketReceiver;
import dan200.computercraft.api.network.PacketSender;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** No command interpreter. Both ends must explicitly subscribe and consume events in Lua. */
public final class SatelliteRadio implements ILuaAPI, PacketReceiver, PacketSender {
    private static final Set<SatelliteRadio> LISTENERS = ConcurrentHashMap.newKeySet();
    private final Set<Integer> channels = ConcurrentHashMap.newKeySet();
    private final IComputerSystem computer;
    private volatile PacketNetwork wireless;
    private volatile Vec3 position = Vec3.ZERO;
    private volatile Level level;

    SatelliteRadio(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override public String[] getNames() { return new String[]{"satcom"}; }

    @LuaFunction(mainThread = true)
    public final synchronized void open(int channel) throws LuaException {
        validate(channel);
        if (channels.size() >= 16 && !channels.contains(channel)) throw new LuaException("16 channels already open");
        level = computer.getLevel();
        channels.add(channel);
        LISTENERS.add(this);
        refresh();
    }

    @LuaFunction(mainThread = true)
    public final synchronized void close(int channel) {
        channels.remove(channel);
        if (channels.isEmpty()) shutdown();
    }

    @Override public synchronized void shutdown() {
        LISTENERS.remove(this);
        channels.clear();
        disconnect();
    }

    private void disconnect() {
        if (wireless != null) wireless.removeReceiver(this);
        wireless = null;
    }

    // CC calls update on the server thread. Modems may deliver packets from a computer thread.
    @Override public synchronized void update() {
        if (!channels.isEmpty()) refresh();
    }

    private void refresh() {
        level = computer.getLevel();
        var craft = OrbitComputers.onboard(computer);
        if (craft == null) {
            disconnect();
            return;
        }
        var center = SableOrbits.center(craft);
        position = new Vec3(center.x, center.y, center.z);
        if (wireless == null) {
            wireless = ComputerCraftAPI.getWirelessNetwork(computer.getLevel().getServer());
            wireless.addReceiver(this);
        }
    }

    private static void validate(int channel) throws LuaException {
        if (channel < 0 || channel > 65535) throw new LuaException("Expected channel 0..65535");
    }

    @LuaFunction(mainThread = true)
    public final void transmit(int channel, int reply, String message) throws LuaException {
        validate(channel);
        validate(reply);
        if (message.length() > 16384) throw new LuaException("Maximum packet size is 16384 bytes");
        boolean aboard = OrbitComputers.onboard(computer) != null;
        var server = computer.getLevel().getServer();
        for (var listener : LISTENERS) {
            if (listener == this || listener.level.getServer() != server || !listener.channels.contains(channel)) continue;
            if (aboard != (OrbitComputers.onboard(listener.computer) != null))
                listener.computer.queueEvent("satcom_message", channel, reply, message, "link");
        }
        if (aboard) {
            level = computer.getLevel();
            ComputerCraftAPI.getWirelessNetwork(server).transmitInterdimensional(new Packet(channel, reply, message, this));
        }
    }

    @Override public Level getLevel() { return level; }
    @Override public Vec3 getPosition() { return position; }
    @Override public String getSenderID() { return computer.getID() + "_satcom"; }
    @Override public double getRange() { return 0; }
    @Override public boolean isInterdimensional() { return true; }
    @Override public void receiveSameDimension(Packet packet, double distance) { receiveDifferentDimension(packet); }
    @Override public void receiveDifferentDimension(Packet packet) {
        if (packet.sender() instanceof SatelliteRadio || !channels.contains(packet.channel())) return;
        if (packet.payload() instanceof String message && message.length() <= 16384)
            computer.queueEvent("satcom_message", packet.channel(), packet.replyChannel(), message, "modem");
    }
}
