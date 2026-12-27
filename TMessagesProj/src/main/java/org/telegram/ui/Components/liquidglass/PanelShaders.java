package org.telegram.ui.Components.liquidglass;

/**
 * M3 material for large static or live panels: the M2 bar optics (BarShaders.MATH) on a rounded rect with
 * per-corner radii. Edge refraction, seven-point spectral split, narrow top sheen, bright rim, inner dark edge.
 * Optics from the MIT sources named in BarMotion.java.
 */
final class PanelShaders {
    private static final String INPUTS = """
        uniform shader image;
        uniform float density; // shader px per dp
        uniform float2 center;
        uniform float2 half0;  // half size, px
        uniform float4 radii;  // top-left, top-right, bottom-right, bottom-left, px
        uniform float dark;
        uniform float frost;   // 0 = sharp backdrop, 1 = frosted backdrop
        uniform float4 tint;   // readability cover (rgb, amount)
        uniform float tone;    // 1 = the accepted bar face's tone curve
        uniform float dim;     // window dim already on the screen but not in the snapshot
        uniform float opacity;
        uniform float outside; // 1 = pass the source through outside the shape (RenderEffect)
        """;
    private static final String COARSE_TAPS = """
        float3 coarse(float2 p) {
            float d = 2.0*density;
            return 0.25*(float3(image.eval(p+float2(d,d)).rgb)+float3(image.eval(p+float2(-d,d)).rgb)
                +float3(image.eval(p+float2(d,-d)).rgb)+float3(image.eval(p+float2(-d,-d)).rgb));
        }
        """;
    private static final String COARSE_MIP = """
        uniform shader mip;
        float3 coarse(float2 p) { return float3(mip.eval(p).rgb); }
        """;
    private static final String BODY = """
        float3 shape(float2 q) { // q in dp from the centre
            float2 h = half0/density;
            float r = q.x<0.0 ? (q.y<0.0 ? radii.x : radii.w) : (q.y<0.0 ? radii.y : radii.z);
            r = min(r/density,min(h.x,h.y));
            float2 v = abs(q)-(h-r);
            float2 m = max(v,0.0);
            float d = length(m)+min(max(v.x,v.y),0.0)-r;
            float2 n = length(m)>0.0001 ? m/length(m) : (v.x>v.y ? float2(1,0) : float2(0,1));
            n *= float2(q.x<0.0 ? -1.0 : 1.0, q.y<0.0 ? -1.0 : 1.0);
            return float3(n,d);
        }
        float3 face(float2 p) {
            float3 sharp = float3(image.eval(p).rgb);
            float3 c = frost>0.0 ? mix(sharp,coarse(p),frost) : sharp;
            if (tone>0.0) {
                float y = luma(c);
                float sat = mix(1.2,1.3,dark)*(1.0-0.38*smoothstep(0.12,0.72,hue(c)));
                float t = mix(128.0,30.0,dark)/255.0+y*(mix(0.55,0.62,dark)-mix(0.06,0.34,dark)*y);
                c = clamp(t+(c-y)*sat,0.0,1.0);
            }
            c *= 1.0-dim;
            return mix(c,tint.rgb,tint.a);
        }
        float3 seen(float2 q) { // the face bent at the rim
            float3 f = shape(q);
            float2 h = half0/density;
            float side = 2.0*min(h.x,h.y);
            float pull = min(side*0.5,30.0)*profile(max(-f.z,0.0),min(20.0,side*0.25));
            return face(center+(q-f.xy*pull)*density);
        }
        half4 main(float2 p) {
            float2 q = (p-center)/density;
            float3 f = shape(q);
            float a = cover(f.z);
            float4 under = outside>0.0 ? float4(image.eval(p)) : float4(0);
            if (a<=0.0) return half4(under*opacity);
            float depth = max(-f.z,0.0);
            float3 col = seen(q);
            if (depth<14.0) {
                float2 h = half0/density;
                float2 way = float2(-0.258819*f.x+0.965926*f.y,0.965926*f.x+0.258819*f.y)
                    *(min(2.0*min(h.x,h.y),64.0)/57.0);
                float3 w1 = seen(q+way), c1 = seen(q-way);
                float3 w2 = seen(q+2.0*way), c2 = seen(q-2.0*way);
                float3 w3 = seen(q+3.0*way), c3 = seen(q-3.0*way);
                float3 split = float3((w1.r+2.0*w2.r+3.0*w3.r)/6.0,
                    (3.0*col.g+2.0*(w1.g+c1.g)+w2.g+c2.g)/9.0,(c1.b+2.0*c2.b+3.0*c3.b)/6.0);
                col = mix(col,split,(1.0-depth/14.0)*smoothstep(0.0,1.0/density,depth));
            }
            col = faceLight(col,f.xy,f.z,mix(0.198,0.275,dark),mix(0.099,0.0825,dark));
            float inner = min(line(-f.z-0.8/density,1.0/density)/max(a,0.0001),1.0);
            col *= 1.0-inner*mix(0.19,0.18,max(-f.y,0.0));
            float top = max(-f.y,0.0);
            float rim = min(line(-f.z,1.15/density)/max(a,0.0001),1.0)*mix(0.64,0.91,dark)*(0.34+0.66*top*top);
            col += (1.0-col)*rim;
            float4 glass = float4(col,1.0);
            return half4(mix(under,glass,a)*opacity);
        }
        """;
    /** Paint shader over a snapshot: {@code mip} is the frosted copy. */
    static final String SNAPSHOT = INPUTS + COARSE_MIP + BarShaders.MATH + BODY;
    /** RenderEffect over a live node: only {@code image} can be bound. */
    static final String LIVE = INPUTS + COARSE_TAPS + BarShaders.MATH + BODY;

    private PanelShaders() {}
}
