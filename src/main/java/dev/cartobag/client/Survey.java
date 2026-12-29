package dev.cartobag.client;

import net.minecraft.client.Minecraft;
import dev.cartobag.PaperSupply;
import dev.cartobag.CartographerBag;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.LevelResource;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

import static net.minecraft.world.level.material.MapColor.Brightness.*;

/** Client-side surface observations. A tile is 8 by 8 chunks, one palette byte per block. */
final class Survey {
    static final int SIZE = 128;
    private static final System.Logger LOG = System.getLogger("cartobag");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("cartobag-cache").factory());
    private static final int[] DEPTHS = {2, 5, 11};
    final int dimension;
    final boolean nether,end;
    private int sliceY;
    private final Path folder;
    Sketch sketch(UUID id) throws IOException {
        if(folder==null)throw new IOException("World not available");
        return new Sketch(folder.resolve("pencil-"+id+".bin"));
    }
    private final LinkedHashMap<Long, Tile> tiles = new LinkedHashMap<>(128,.75f,true);
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int idle, ticks, cursor, radius, lastX=Integer.MIN_VALUE, lastZ=Integer.MIN_VALUE;
    private final ArrayList<Offset> order = new ArrayList<>();
    private record Offset(int x, int z) {}

    // Stage new chunks in RAM. Only the count goes to the server. Apply the
    // paid prefix after confirmation, never reveal unpaid pixels in the atlas.
    private record Patch(Tile tile,int index,byte[] colors) {}
    private final LinkedHashMap<Long,Patch> pending=new LinkedHashMap<>();
    private static int serial;
    private static Survey waiting;
    private int ticket, firstTick;
    private boolean out;

    private void flush(){
        if(pending.isEmpty() || waiting!=null)return;
        waiting=this;
        ticket=++serial;
        ClientPlayNetworking.send(new PaperSupply.SurveyCost(ticket,pending.size(),dimension));
    }

    static void paid(PaperSupply.SurveyPaid reply){
        var s=waiting;
        if(s==null || reply.ticket()!=s.ticket)return;
        waiting=null;
        int left=reply.chunks();
        for(Patch p:s.pending.values()){
            if(left--<=0)break;
            for(int row=0;row<16;row++)
                System.arraycopy(p.colors,16*row,p.tile.pixels,p.index+SIZE*row,16);
            p.tile.revision++;
            p.tile.dirty=true;
        }
        s.pending.clear();
        if(s.detached)s.save();
    }
    private boolean detached;
    void detach(){
        detached=true;
        save();
    }
    static void disconnect(){ waiting=null; }

    private static boolean mapped(Tile tile,int index){
        for(int row=0;row<16;row++)for(int x=0;x<16;x++)
            if(tile.pixels[index+row*SIZE+x]!=0)return true;
        return false;
    }

    static final class Tile {
        final Path path;
        final CompletableFuture<byte[]> loading;
        byte[] pixels;
        int revision;
        boolean dirty;
        Tile(Path path) {
            this.path = path;
            loading = CompletableFuture.supplyAsync(() -> read(path), IO);
        }
        boolean ready() {
            if (pixels == null) {
                pixels = loading.getNow(null);
                if (pixels != null) {
                    for (byte color : pixels) {
                        if (color != 0) { revision = 1; break; }
                    }
                }
            }
            return pixels != null;
        }
    }

    Survey(Minecraft client) {
        var local = client.getSingleplayerServer();
        var remote = client.getCurrentServer();
        String identity = local != null ? "local/" + local.getWorldPath(LevelResource.ROOT).normalize()
                : remote != null ? "remote/" + remote.ip : null;
        dimension=CartographerBag.dimensionCode(client.level);
        nether=dimension==CartographerBag.NETHER;
        end=dimension==CartographerBag.END;
        Path worldFolder = identity == null ? null : client.gameDirectory.toPath().resolve("cartobag")
                .resolve(UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString());
        // Preserve the existing Overworld file layout, including upgraded bags' sketches.
        folder=worldFolder==null ? null : nether ? worldFolder.resolve("the_nether")
                : end ? worldFolder.resolve("the_end") : worldFolder;
    }

    static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }

    Tile tile(int x, int z) {
        long k = key(x,z);
        Tile tile = tiles.get(k);
        if (tile == null) {
            tile = new Tile(folder == null ? null : folder.resolve(x+"_"+z+".bin.gz"));
            tiles.put(k,tile);
            if (tiles.size() > 768) write(tiles.pollFirstEntry().getValue());
        }
        return tile;
    }

    void tick(Minecraft mc) {
        if (++ticks % 300 == 0) save();
        if(waiting!=null)return;
        if(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)return;
        if(!pending.isEmpty() && ticks-firstTick>=5){flush();return;}
        int budget=Math.min(PaperSupply.BATCH,PaperSupply.availableChunks(PaperClient.bag()));
        if(out && budget>0){cursor=0;idle=0;}
        out=budget==0;
        if(!pending.isEmpty() && pending.size()>=budget){flush();return;}
        var center = mc.player.chunkPosition();
        if(nether){
            // Use one continuous map. A small step or jump should not refresh the whole slice.
            int feet=Math.clamp(mc.player.getBlockY(),2,120);
            if(sliceY==0 || Math.abs(feet-sliceY)>2){
                sliceY=feet;
                cursor=idle=0;
            }
        }
        int r = Math.clamp(mc.options.getEffectiveRenderDistance(), 2, 32);
        if (radius != r) {
            idle = 0;
            radius = r;
            order.clear();
            for (int z=-r; z<=r; z++) for (int x=-r; x<=r; x++)
                order.add(new Offset(x,z));
            order.sort(Comparator.comparingInt(o -> o.x*o.x + o.z*o.z));
            cursor = 0;
        }
        if (Math.abs((long)lastX-center.x()) > r || Math.abs((long)lastZ-center.z()) > r) cursor = 0;
        if (lastX != center.x() || lastZ != center.z()) idle = 0;
        lastX=center.x(); lastZ=center.z();
        if (idle > 0) { idle--; return; }
        // Never load additional chunks or force terrain generation. Limit work per tick.
        long until = System.nanoTime() + 1_800_000;
        int count = Math.min(order.size(), 12);
        for (int n=0; n<count; n++) {
            Offset d = order.get(cursor);
            cursor = (cursor+1)%order.size();
            int cx = lastX+d.x, cz = lastZ+d.z;
            var chunk = mc.level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,false);
            if (chunk == null || chunk.isEmpty()) continue;
            Tile t = tile(cx>>3,cz>>3);
            if (!t.ready()) {
                cursor = (cursor+order.size()-1)%order.size();
                break;
            }
            int index=((cz&7)<<4)*SIZE+((cx&7)<<4);
            if(mapped(t,index)) {
                sample(chunk,cx<<4,cz<<4,t,null);
            } else if(budget>0 && !pending.containsKey(key(cx,cz))
                    && ClientPlayNetworking.canSend(PaperSupply.SurveyCost.TYPE)){
                byte[] pixels=new byte[256];
                if(sample(chunk,cx<<4,cz<<4,t,pixels)){
                    if(pending.isEmpty())firstTick=ticks;
                    pending.put(key(cx,cz),new Patch(t,index,pixels));
                    if(pending.size()>=budget){flush();return;}
                }
            }
            if (cursor == 0) { idle = 12; break; }
            if (System.nanoTime() >= until) break;
        }
    }

    // A cut through solid netherrack is a wall. Follow open columns down to the
    // first visible surface (including lava) and allow nearby uphill steps.
    private int netherFloor(LevelChunk chunk,int x,int z,int min){
        int top=sliceY+6;
        int y=sliceY+1;
        while(y<=top && !chunk.getBlockState(pos.set(x,y,z)).isAir())y++;
        if(y>top)return Integer.MIN_VALUE;
        while(y>min && chunk.getBlockState(pos.set(x,y-1,z)).isAir())y--;
        return y-1;
    }

    private boolean sample(LevelChunk chunk, int x0, int z0, Tile tile, byte[] fresh) {
        int min = chunk.getMinY();
        boolean changed = false;
        for (int x=x0; x<x0+16; x++) {
            int previous = Integer.MIN_VALUE;
            for (int z=z0; z<z0+16; z++) {
                int y = nether ? netherFloor(chunk,x,z,min) : chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
                boolean wall=y==Integer.MIN_VALUE;
                MapColor color = MapColor.NONE;
                while (y >= min) {
                    pos.set(x,y,z);
                    var block = chunk.getBlockState(pos);
                    color = block.getMapColor(chunk,pos);
                    if (color != MapColor.NONE) break;
                    y--;
                }
                var shade = previous == Integer.MIN_VALUE || y == previous ? NORMAL : y>previous ? HIGH : LOW;
                if(wall){
                    color=MapColor.NETHER;
                    shade=LOWEST;
                }
                previous = y;
                if (color == MapColor.WATER) {
                    // The server sends WORLD_SURFACE, but not a reliable ocean floor.
                    // Probe only a few depths, always within this loaded column.
                    shade = HIGH;
                    for (int depth : DEPTHS) {
                        if (y-depth < min) break;
                        pos.set(x,y-depth,z);
                        if (chunk.getBlockState(pos).getMapColor(chunk,pos) != MapColor.WATER) break;
                        shade = depth == 2 ? NORMAL : depth == 5 ? LOW : LOWEST;
                    }
                }
                // Reserve zero for unexplored pixels. An explored span of End void
                // stays visible on the map and is charged only on the first survey.
                byte pixel = color!=MapColor.NONE ? color.getPackedId(shade)
                        : end ? MapColor.COLOR_BLACK.getPackedId(LOWEST) : 0;
                int index = (z&127)*SIZE+(x&127);
                if (fresh!=null){
                    fresh[(z-z0)*16+x-x0]=pixel;
                    changed|=pixel!=0;
                } else if (tile.pixels[index] != pixel) {
                    tile.pixels[index] = pixel;
                    changed = true;
                }
            }
        }
        if (fresh==null && changed) { tile.revision++; tile.dirty=true; }
        return changed;
    }

    private static byte[] read(Path path) {
        byte[] data = new byte[SIZE*SIZE];
        if (path == null || !Files.isRegularFile(path)) return data;
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(path)))) {
            in.readFully(data);
        } catch (IOException e) {
            Arrays.fill(data,(byte)0);
            LOG.log(System.Logger.Level.WARNING,"Cannot read " + path,e);
        }
        return data;
    }

    void save() { tiles.values().forEach(Survey::write); }

    private static void write(Tile t) {
        if (!t.dirty || t.path == null) return;
        t.dirty = false;
        var data = t.pixels.clone();
        IO.execute(() -> {
            try {
                Files.createDirectories(t.path.getParent());
                Path tmp = t.path.resolveSibling(t.path.getFileName()+".tmp");
                try (var out = new GZIPOutputStream(Files.newOutputStream(tmp))) { out.write(data); }
                try {
                    Files.move(tmp,t.path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp,t.path,StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING,"Cannot write "+t.path,e);
            }
        });
    }

    static void finish() {
        IO.shutdown();
        try { IO.awaitTermination(3,TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}

