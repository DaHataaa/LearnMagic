package com.learnmagic.engine;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.learnmagic.gfx.Art;

/**
 * Learn Magic's own 2D render + lighting pipeline on top of libGDX:
 *
 *   1. WORLD pass   - tiles / sorted sprites / normal particles render straight
 *                     into a full-window framebuffer. The camera matrix keeps
 *                     fractional world coordinates, so scrolling has real
 *                     screen-pixel (sub-logical-pixel) precision: no 1-pixel
 *                     stepping / jerking while the camera follows the hero.
 *   2. LIGHT + SHADOW pass - a logical-resolution framebuffer with a stencil
 *                     buffer is cleared to the scene's ambient colour. Every
 *                     light adds a two-lobe radial falloff (wide pool + hot
 *                     core) with additive blending. Shadow-casting lights first
 *                     rasterise the wedges behind occluders (rect footprints,
 *                     circles for trees / props / characters) into the stencil
 *                     buffer in six nested bands: a dark contact core right
 *                     behind the object, then progressively lighter shells.
 *                     The outermost band always reaches past the edge of the
 *                     light pool, so a shadow never ends while the light still
 *                     shines there. The light is then added in eight stencil
 *                     levels (100% / 62% / 46% / 33% / 23% / 15% / 9% / 4%).
 *                     Overlapping lights stay correct because each light is
 *                     masked on its own and added additively.
 *   3. COMPOSITE    - a fullscreen shader multiplies world (nearest, crisp
 *                     pixels) by the light map (linear, soft pools) and writes
 *                     the window. An unlit overlay pass (blooms, particles,
 *                     markers, damage numbers, reticle, HUD) is drawn on top
 *                     afterwards, so emissive things never go dark.
 */
public final class SceneRenderer implements Disposable {
    private final Art art;
    private FrameBuffer worldFbo;
    private FrameBuffer lightFbo;
    private int worldW, worldH;
    private int lightW, lightH;
    private final OrthographicCamera lightCam = new OrthographicCamera();
    private final ShaderProgram shader;
    private final Mesh quad;
    private final Color clearTmp = new Color();

    // scratch buffer for shadow volumes (triangles in SpriteBatch vertex layout: x, y, packedColor, u, v)
    private float[] shadowVerts = new float[30 * 64];
    private int shadowVertCount;

    // Shadow shells, indexed by the stencil value they write (0 = darkest contact core).
    // Lengths are world px behind the occluder silhouette; -1 means "all the way to the
    // light's reach", so a shadow never stops earlier than the light itself.
    private static final float[] BAND_LEN = {5f, 10f, 16f, 24f, 34f, 48f, -1f};
    // Untouched stencil = BAND_LEN.length (fully lit); bands are drawn longest -> shortest,
    // the shorter (darker) one overwrites at overlaps.
    private static final int STENCIL_LIT = BAND_LEN.length;
    // light strength per stencil level: 0 = darkest contact core, STENCIL_LIT = full light
    private static final float[] LEVEL_STRENGTH = {0.04f, 0.09f, 0.15f, 0.23f, 0.33f, 0.46f, 0.62f, 1.0f};

    private static final float[] QUAD_VERTICES = {
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            1f, 1f, 1f, 1f,
            -1f, 1f, 0f, 1f
    };
    private static final short[] QUAD_INDICES = {0, 1, 2, 2, 3, 0};

    private static final String VERT =
            "attribute vec2 a_position;\n" +
            "attribute vec2 a_texCoord0;\n" +
            "varying vec2 v_uv;\n" +
            "void main() {\n" +
            "    v_uv = a_texCoord0;\n" +
            "    gl_Position = vec4(a_position, 0.0, 1.0);\n" +
            "}\n";

    private static final String FRAG =
            "#ifdef GL_ES\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 v_uv;\n" +
            "uniform sampler2D u_world;\n" +
            "uniform sampler2D u_light;\n" +
            "void main() {\n" +
            "    vec3 w = texture2D(u_world, v_uv).rgb;\n" +
            "    vec3 l = texture2D(u_light, v_uv).rgb;\n" +
            "    vec3 c = w * l;\n" +
            // soft shoulder: keeps hot lamp centres from clipping harshly to flat colour
            "    c = c / (1.0 + max(c - 0.82, 0.0) * 0.55);\n" +
            // tiny dither hides 8-bit banding in soft light falloffs
            "    float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);\n" +
            "    c += (n - 0.5) * (1.5 / 255.0);\n" +
            "    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);\n" +
            "}\n";

    public SceneRenderer(Art art) {
        this.art = art;
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new IllegalStateException("Lighting shader failed: " + shader.getLog());
        }
        quad = new Mesh(false, 4, 6,
                new VertexAttribute(Usage.Position, 2, "a_position"),
                new VertexAttribute(Usage.TextureCoordinates, 2, "a_texCoord0"));
        quad.setVertices(QUAD_VERTICES);
        quad.setIndices(QUAD_INDICES);
    }

    /** Width of the full-window world framebuffer (real screen pixels). */
    public int bufferWidth() {
        return worldW;
    }

    /** Height of the full-window world framebuffer (real screen pixels). */
    public int bufferHeight() {
        return worldH;
    }

    /** Width of the logical-resolution light map. */
    public int lightWidth() {
        return lightW;
    }

    /** Height of the logical-resolution light map. */
    public int lightHeight() {
        return lightH;
    }

    private void ensureWorldSize(int w, int h) {
        if (worldFbo != null && worldW == w && worldH == h) return;
        if (worldFbo != null) worldFbo.dispose();
        worldW = w;
        worldH = h;
        worldFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        worldFbo.getColorBufferTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
    }

    private void ensureLightSize(int w, int h) {
        if (lightFbo != null && lightW == w && lightH == h) return;
        if (lightFbo != null) lightFbo.dispose();
        lightW = w;
        lightH = h;
        lightFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false, true);
        // smooth the logical-resolution light map so pools and shadow edges are soft at any window scale
        lightFbo.getColorBufferTexture().setFilter(TextureFilter.Linear, TextureFilter.Linear);
    }

    /**
     * Starts the world pass: renders into the full-window framebuffer and
     * clears it. The caller sets the camera projection (fractional position!),
     * begins its batch, draws the lit world, ends the batch and calls
     * {@link #endWorld()}.
     */
    public void beginWorld(Color clearColor) {
        int bw = Math.max(1, Gdx.graphics.getBackBufferWidth());
        int bh = Math.max(1, Gdx.graphics.getBackBufferHeight());
        ensureWorldSize(bw, bh);
        worldFbo.begin();
        clearTmp.set(clearColor);
        Gdx.gl.glClearColor(clearTmp.r, clearTmp.g, clearTmp.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
    }

    public void endWorld() {
        worldFbo.end();
    }

    /**
     * Renders the light + shadow map for the given camera / time into the
     * stencil-enabled light framebuffer. Call after {@link #endWorld()} with
     * the SpriteBatch idle and before {@link #composite()}.
     */
    public void renderLighting(SpriteBatch batch, Lighting lighting, OrthographicCamera worldCam, float time) {
        int lw = Math.max(1, Math.round(worldCam.viewportWidth));
        int lh = Math.max(1, Math.round(worldCam.viewportHeight));
        ensureLightSize(lw, lh);
        lightCam.viewportWidth = lw;
        lightCam.viewportHeight = lh;
        lightCam.zoom = 1f;
        lightCam.position.set(worldCam.position.x, worldCam.position.y, 0f);
        lightCam.update();

        lightFbo.begin();
        Color amb = lighting.ambient;
        Gdx.gl.glClearColor(amb.r, amb.g, amb.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        float camMinX = worldCam.position.x - lw * 0.5f;
        float camMaxX = worldCam.position.x + lw * 0.5f;
        float camMinY = worldCam.position.y - lh * 0.5f;
        float camMaxY = worldCam.position.y + lh * 0.5f;

        batch.setProjectionMatrix(lightCam.combined);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);

        // 1) lights that are not blocked by anything: one plain additive pass
        batch.begin();
        for (int pass = 0; pass < 2; pass++) {
            Array<Light2D> arr = pass == 0 ? lighting.lights : lighting.dynamic;
            for (int i = 0; i < arr.size; i++) {
                Light2D l = arr.get(i);
                if (l.castShadows) continue;
                if (l.x + l.radius < camMinX || l.x - l.radius > camMaxX
                        || l.y + l.radius < camMinY || l.y - l.radius > camMaxY) continue;
                drawGlow(batch, l, time, 1f);
            }
        }
        batch.end();

        // 2) shadow-casting lights: stencil the occluder wedges, then light only what is visible
        for (int pass = 0; pass < 2; pass++) {
            Array<Light2D> arr = pass == 0 ? lighting.lights : lighting.dynamic;
            for (int i = 0; i < arr.size; i++) {
                Light2D l = arr.get(i);
                if (!l.castShadows) continue;
                if (l.x + l.radius < camMinX || l.x - l.radius > camMaxX
                        || l.y + l.radius < camMinY || l.y - l.radius > camMaxY) continue;
                if (l.intensityAt(time) <= 0.002f) continue;
                drawShadowedLight(batch, lighting, l, time);
            }
        }

        batch.setColor(Color.WHITE);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        lightFbo.end();
        Gdx.gl.glDisable(GL20.GL_STENCIL_TEST);
        Gdx.gl.glColorMask(true, true, true, true);
    }

    /** Adds one light on top of the light map: a wide soft pool + a hot core (two-lobe falloff). */
    private void drawGlow(SpriteBatch batch, Light2D l, float time, float strength) {
        float inten = l.intensityAt(time) * strength;
        if (inten <= 0.002f) return;
        float rr = l.radius;
        float a1 = inten * 0.62f;
        batch.setColor(l.r * a1, l.g * a1, l.b * a1, 1f);
        batch.draw(art.glow, l.x - rr, l.y - rr, rr * 2f, rr * 2f);
        if (l.core > 0f) {
            float rc = rr * l.core;
            float a2 = inten * 0.5f;
            batch.setColor(l.r * a2, l.g * a2, l.b * a2, 1f);
            batch.draw(art.glow, l.x - rc, l.y - rc, rc * 2f, rc * 2f);
        }
    }

    private void drawShadowedLight(SpriteBatch batch, Lighting lighting, Light2D l, float time) {
        // --- stencil pass: start fully lit, then nested shells write 5 -> 4 -> 3 -> 2 -> 1 -> 0
        Gdx.gl.glClearStencil(STENCIL_LIT);
        Gdx.gl.glClear(GL20.GL_STENCIL_BUFFER_BIT);
        Gdx.gl.glEnable(GL20.GL_STENCIL_TEST);
        Gdx.gl.glStencilMask(0xFF);
        Gdx.gl.glStencilOp(GL20.GL_KEEP, GL20.GL_KEEP, GL20.GL_REPLACE);
        Gdx.gl.glColorMask(false, false, false, false);
        boolean any = false;
        for (int value = STENCIL_LIT - 1; value >= 0; value--) {
            buildShadowVolume(lighting, l, BAND_LEN[value]);
            if (shadowVertCount == 0) continue;
            any = true;
            Gdx.gl.glStencilFunc(GL20.GL_ALWAYS, value, 0xFF);
            batch.begin();
            batch.setColor(Color.WHITE);
            batch.draw(art.white.getTexture(), shadowVerts, 0, shadowVertCount * 5);
            batch.end();
        }
        Gdx.gl.glColorMask(true, true, true, true);
        if (!any) {
            // nothing between the light and the world: plain additive pass
            Gdx.gl.glDisable(GL20.GL_STENCIL_TEST);
            batch.begin();
            drawGlow(batch, l, time, 1f);
            batch.end();
            return;
        }

        // --- light pass: one additive pass per stencil level, darkest core -> full light
        Gdx.gl.glStencilOp(GL20.GL_KEEP, GL20.GL_KEEP, GL20.GL_KEEP);
        for (int level = STENCIL_LIT; level >= 0; level--) {
            Gdx.gl.glStencilFunc(GL20.GL_EQUAL, level, 0xFF);
            batch.begin();
            drawGlow(batch, l, time, LEVEL_STRENGTH[level]);
            batch.end();
        }
        Gdx.gl.glDisable(GL20.GL_STENCIL_TEST);
    }

    // =========================================================================
    // Shadow volumes: for a point light, every occluder blocks the wedge behind
    // it (from the light's point of view). All wedges are accumulated as
    // triangles in world coordinates and rasterised into the stencil buffer.
    // =========================================================================

    private int buildShadowVolume(Lighting lighting, Light2D l, float len) {
        shadowVertCount = 0;
        collectShadows(lighting.occluders, l, len);
        collectShadows(lighting.dynamicOccluders, l, len);
        // invariant: the volume is a list of 4-vertex quads (SpriteBatch's indexed quad topology)
        if ((shadowVertCount & 3) != 0) throw new IllegalStateException("shadow volume must be made of quads");
        return shadowVertCount;
    }

    private void collectShadows(Array<Occluder> list, Light2D l, float len) {
        for (int i = 0; i < list.size; i++) {
            Occluder o = list.get(i);
            if (!o.enabled) continue;
            if (l.ignoreTag != null && l.ignoreTag == o.tag) continue;
            if (o.type == Occluder.CIRCLE) {
                addCircleShadow(l, o.cx, o.cy, o.r, len);
            } else {
                addRectShadow(l, o.x, o.y, o.w, o.h, len);
            }
        }
    }

    /** How far from the light the shadow shell reaches: {@code len < 0} = all the way to the pool edge. */
    private float shellFar(Light2D l, float baseDist, float len) {
        return len < 0f ? l.radius + 4f : baseDist + len;
    }

    /**
     * Circle occluder: the shadow is the wedge between the two tangent rays behind the
     * circle. Each shell stretches its own length past the tangent points; the outermost
     * shell ({@code len < 0}) reaches past the edge of the light pool.
     */
    private void addCircleShadow(Light2D l, float cx, float cy, float r, float len) {
        float dx = cx - l.x;
        float dy = cy - l.y;
        float d2 = dx * dx + dy * dy;
        if (d2 <= r * r + 1e-4f) return; // light is inside / on the circle
        float reach = l.radius + r;
        if (d2 > reach * reach) return;   // shadow would start beyond the light's reach
        float d = (float) Math.sqrt(d2);
        float base = MathUtils.atan2(dy, dx);
        float beta = (float) Math.asin(Math.min(1f, r / d));
        float tangentLen = (float) Math.sqrt(Math.max(0f, d2 - r * r));
        if (tangentLen > l.radius) return; // occluder sits outside the pool
        float far = shellFar(l, tangentLen, len);
        if (far <= tangentLen + 0.05f) return;
        float a1 = base + beta;
        float a2 = base - beta;
        float c1 = MathUtils.cos(a1), s1 = MathUtils.sin(a1);
        float c2 = MathUtils.cos(a2), s2 = MathUtils.sin(a2);
        float t1x = l.x + c1 * tangentLen, t1y = l.y + s1 * tangentLen;
        float t2x = l.x + c2 * tangentLen, t2y = l.y + s2 * tangentLen;
        float f1x = l.x + c1 * far, f1y = l.y + s1 * far;
        float f2x = l.x + c2 * far, f2y = l.y + s2 * far;
        pushQuad(t1x, t1y, f1x, f1y, f2x, f2y, t2x, t2y);
    }

    /** Rect occluder: every edge whose exterior faces the light casts its shadow shell behind the rect. */
    private void addRectShadow(Light2D l, float x0, float y0, float w, float h, float len) {
        float x1 = x0 + w;
        float y1 = y0 + h;
        float nx = MathUtils.clamp(l.x, x0, x1);
        float ny = MathUtils.clamp(l.y, y0, y1);
        float qx = nx - l.x, qy = ny - l.y;
        if (qx * qx + qy * qy > l.radius * l.radius) return; // light does not reach the rect
        addEdgeShadow(l, x0, y0, x1, y0, len); // bottom    (CCW: interior is above)
        addEdgeShadow(l, x1, y0, x1, y1, len); // right     (interior is to the left)
        addEdgeShadow(l, x1, y1, x0, y1, len); // top       (interior is below)
        addEdgeShadow(l, x0, y1, x0, y0, len); // left      (interior is to the right)
    }

    private void addEdgeShadow(Light2D l, float ax, float ay, float bx, float by, float len) {
        // cross > 0: light is on the interior side of a CCW edge -> the edge faces away, no shadow
        float cross = (bx - ax) * (l.y - ay) - (by - ay) * (l.x - ax);
        if (cross >= -0.001f) return;
        float adx = ax - l.x, ady = ay - l.y;
        float bdx = bx - l.x, bdy = by - l.y;
        float al = (float) Math.sqrt(adx * adx + ady * ady);
        float bl = (float) Math.sqrt(bdx * bdx + bdy * bdy);
        if (al < 0.5f || bl < 0.5f) return;
        float farA = Math.max(shellFar(l, al, len), al + 0.05f);
        float farB = Math.max(shellFar(l, bl, len), bl + 0.05f);
        if (len < 0f && Math.min(farA, farB) > l.radius + 4f - 0.01f && al > l.radius + 4f && bl > l.radius + 4f) return;
        float apx = l.x + adx * (farA / al), apy = l.y + ady * (farA / al);
        float bpx = l.x + bdx * (farB / bl), bpy = l.y + bdy * (farB / bl);
        pushQuad(ax, ay, bx, by, bpx, bpy, apx, apy);
    }

    private void ensureShadowCapacity(int addVerts) {
        int needed = (shadowVertCount + addVerts) * 5;
        if (needed <= shadowVerts.length) return;
        float[] grown = new float[Math.max(needed, shadowVerts.length * 2)];
        System.arraycopy(shadowVerts, 0, grown, 0, shadowVertCount * 5);
        shadowVerts = grown;
    }

    /**
     * Adds one convex wedge quad (corners in order a-b-c-d around the perimeter).
     * IMPORTANT: SpriteBatch.draw(Texture, float[], offset, count) renders raw
     * vertices with its indexed quad topology (4 vertices -> triangles 0,1,2 + 2,3,0),
     * so every shadow volume MUST be supplied as 4-vertex quads. Passing 6 vertices
     * (two triangles) per quad misaligns that index pattern and connects vertices of
     * different occluders into phantom shadows.
     */
    private void pushQuad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
        ensureShadowCapacity(4);
        pushVertex(ax, ay);
        pushVertex(bx, by);
        pushVertex(cx, cy);
        pushVertex(dx, dy);
    }

    private void pushVertex(float x, float y) {
        int i = shadowVertCount * 5;
        shadowVerts[i] = x;
        shadowVerts[i + 1] = y;
        shadowVerts[i + 2] = 1f; // colour bits (writes are masked off in the stencil pass)
        shadowVerts[i + 3] = 0f;
        shadowVerts[i + 4] = 0f;
        shadowVertCount++;
    }

    /**
     * Multiplies world * light with a fullscreen shader onto the backbuffer and
     * restores the window viewport. After this the caller draws HUD / unlit
     * overlays directly to the backbuffer.
     */
    public void composite() {
        Gdx.gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
        HdpiUtils.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        Gdx.gl.glClearColor(0.02f, 0.016f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        shader.bind();
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        worldFbo.getColorBufferTexture().bind(0);
        lightFbo.getColorBufferTexture().bind(1);
        shader.setUniformi("u_world", 0);
        shader.setUniformi("u_light", 1);
        quad.render(shader, GL20.GL_TRIANGLES, 0, 6);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
    }

    @Override
    public void dispose() {
        if (worldFbo != null) worldFbo.dispose();
        if (lightFbo != null) lightFbo.dispose();
        shader.dispose();
        quad.dispose();
    }
}
