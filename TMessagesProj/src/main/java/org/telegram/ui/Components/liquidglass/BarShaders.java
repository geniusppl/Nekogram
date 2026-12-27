package org.telegram.ui.Components.liquidglass;

/** Shared M2 optics. AGSL adaptation of engine.ts tabField/tabLens/tabFace/faceGlass.
 *  MIT notices for the source optics and motion accompany BarMotion.java.
 */
final class BarShaders {
    private static final String BAR_UNIFORMS = """
        uniform shader image;
        uniform shader mip;
        uniform float density;
        uniform float4 trackBox; // centre and half size, device px in bar-local space
        uniform float4 world;    // scale xy and translation xy back into the M1 backdrop
        uniform float4 glow;     // contact xy, reach in px, intensity
        uniform float dark;
        """;
    /** Optics helpers shared with PanelShaders; they need the {@code density} uniform. */
    static final String MATH = """
        float3 field(float2 p, float2 h) {
            float r = min(h.x,h.y);
            float2 v = p-clamp(p,r-h,h-r);
            float l = length(v);
            return float3(l>0.0001 ? v/l : float2(0,-1),l-r);
        }
        float profile(float depth, float band) {
            float t = clamp(depth/max(band,0.0001),0.0,1.0);
            return 1.0-sqrt(t*(2.0-t));
        }
        float cover(float d) {
            return 1.0-smoothstep(-0.8/density,0.8/density,d);
        }
        float line(float d, float width) {
            return max((7.0*(cover(d-width*0.173)+cover(d-width*0.827))
                +16.0*cover(d-width*0.5))/30.0-cover(d),0.0);
        }
        float edge(float x) {
            float a = abs(x)*0.70710678;
            float t = 1.0+a*(0.278393+a*(0.230389+a*(0.000972+a*0.078108)));
            t *= t;
            return 0.5*(1.0+sign(x)*(1.0-1.0/(t*t)));
        }
        float luma(float3 c) { return dot(c,float3(0.2126,0.7152,0.0722)); }
        float peak(float3 x) { return max(max(x.r,x.g),x.b); }
        float hue(float3 x) { return peak(x)-min(min(x.r,x.g),x.b); }
        float3 faceLight(float3 seen, float2 n, float d, float shine, float sheen) {
            if (d<=-18.0) return seen;
            float depth = max(-d,0.0);
            float facing = -n.y;
            float bump = depth<7.0 ? smoothstep(0.0,7.0,depth) : 1.0-smoothstep(7.0,18.0,depth);
            seen *= 1.0-0.019*(max(facing,0.0)*bump+(1.0-abs(facing))*(1.0-smoothstep(5.0,17.0,depth)));
            float k = abs(facing*facing*facing);
            seen += (1.0-seen)*sheen*k*max(1.0-depth/6.0,0.0);
            return min(seen+shine*k*line(-d,1.02)/max(cover(d),0.0001),float3(1.0));
        }
        """;
    private static final String COMMON = BAR_UNIFORMS + MATH;
    private static final String BAR_FIELD = """
        float3 trackField(float2 p, float2 h) { return field(p,h); }
        float trackShadow(float2 q, float2 h) {
            return mix(0.12,0.18,dark)*(1.0-edge(trackField(q-float2(0,8),h).z/24.0));
        }
        """;
    private static final String FOLDER_FIELD = """
        uniform float trackCorner;
        // The flat folder track is inset against chat chrome. Only the raised lens casts a shadow.
        float trackShadow(float2 q, float2 h) { return 0.0; }
        float3 trackField(float2 p, float2 h) {
            float r = min(trackCorner,min(h.x,h.y));
            float2 v = p-clamp(p,r-h,h-r);
            float l = length(v);
            return float3(l>0.0001 ? v/l : float2(0,-1),l-r);
        }
        """;
    private static final String GROUND = """
        float3 ground(float2 p) {
            float2 at = p*world.xy+world.zw;
            float3 f = trackField((p-trackBox.xy)/density,trackBox.zw/density);
            float mask = cover(f.z);
            if (mask<=0.0) return float3(image.eval(at).rgb);
            float shortSide = 2.0*min(trackBox.z,trackBox.w)/density;
            float pull = min(shortSide*0.5,60.0)*profile(max(-f.z,0.0),min(20.0,shortSide*0.25));
            float2 uv = at-f.xy*pull*density*world.xy;
            // The existing M1 coarse mip replaces the demo's 32-tap frosted face. Keep the
            // near ray too: the strip is already downsampled, and another full blur loses ink.
            float3 frost = mix(float3(image.eval(uv).rgb),float3(mip.eval(uv).rgb),0.5);
            float y = luma(frost);
            float sat = mix(1.2,1.3,dark)*(1.0-0.38*smoothstep(0.12,0.72,hue(frost)));
            float tone = mix(128.0,30.0,dark)/255.0+y*(mix(0.55,0.62,dark)-mix(0.06,0.34,dark)*y);
            float3 glass = clamp(tone+(frost-y)*sat,0.0,1.0);
            if (glow.w>0.0) {
                float2 delta = (p-glow.xy)/max(glow.z,1.0);
                float flash = glow.w*exp(-dot(delta,delta));
                float lum = max(luma(glass),0.0001);
                glass = min(glass*(pow(lum,1.0/(1.0+flash))/lum),float3(1.0));
            }
            if (mask>=1.0) return glass;
            return mix(float3(image.eval(at).rgb),glass,mask);
        }
        """;
    private static final String TRACK_BODY = """
        half4 main(float2 p) {
            float2 q = (p-trackBox.xy)/density;
            float2 h = trackBox.zw/density;
            float3 f = trackField(q,h);
            float d = f.z;
            float a = cover(d);
            float shade = trackShadow(q,h);
            float3 glass = float3(0);
            if (a>0.0) {
                glass = faceLight(ground(p),f.xy,d,mix(0.198*1.5,0.275,dark),mix(0.099,0.0825,dark));
                float inside = max(-d,0.0);
                if (inside<12.0) {
                    // Same spill profile as faceGlass; reflect only the available strip.
                    float2 at = (p-f.xy*d*density)*world.xy+world.zw;
                    float2 ray = f.xy*12.0*density*world.xy;
                    float3 near = float3(mip.eval(at+ray).rgb);
                    float3 delta = max(near-float3(mip.eval(at).rgb),0.0);
                    float wash = 1.0-inside/12.0;
                    float amount = smoothstep(0.008,0.075,hue(near))*(0.3*wash*wash+0.66*line(-d,1.2));
                    glass += (1.0-glass)*delta*amount;
                }
            }
            return half4(half3(glass*a),half(a+shade*(1.0-a)));
        }
        """;
    private static final String LENS_INPUTS = """
        uniform shader front;
        uniform float4 lensBox;
        uniform float4 optical;  // lift, size, dispersion switch, layer opacity
        uniform float4 restInk;  // colour and opacity of the flat pill as it fades under the lens
        """;
    private static final String BAR_LENS_LIGHT = """
        float innerShade(float d, float a, float ny) {
            return min(line(-d,0.9/density)/max(a,0.0001),1.0)*mix(0.16,0.07*(1.0-abs(ny)),dark);
        }
        float rimLight(float d, float ny) { return 0.0; }
        """;
    private static final String FOLDER_LENS_LIGHT = """
        float innerShade(float d, float a, float ny) {
            // Keep the fine dark line inside, behind the specular lip.
            float band = line(-d-0.8/density,1.0/density)/max(a,0.0001);
            return min(band,1.0)*mix(0.19,0.18, max(-ny,0.0));
        }
        float rimLight(float d, float ny) {
            float top = max(-ny,0.0);
            return optical.x*line(d,1.15/density)*mix(0.64,0.91,dark)*(0.34+0.66*top*top);
        }
        """;
    private static final String LENS_BODY = """
        float3 seen(float2 q, float2 h) {
            float3 f = field(q,h);
            float2 p = lensBox.xy+q*density;
            if (f.z>=0.0) return ground(p);
            float depth = -f.z;
            float size = 2.0*min(h.x,h.y);
            float up = optical.x;
            float inner = min(60.0,0.15*size)*up*profile(depth,min(0.1*size,20.0)*up);
            float below = 9.0*optical.y*profile(depth+inner,36.0);
            float2 backAt = p+f.xy*(below*up-inner)*density;
            float3 back = ground(backAt);
            back = mix(back,restInk.rgb,restInk.a*cover(field((backAt-lensBox.xy)/density,h).z));
            float material = 0.2*size*up*profile(depth,0.16*size);
            float content = 17.5*up*profile(depth+material,11.2);
            float2 frontAt = lensBox.xy+(q-f.xy*(material+content))*density/(1.0+0.16*optical.y);
            float4 ink = float4(front.eval(frontAt));
            ink.rgb = min(ink.rgb+ink.a*dark*0.62*max(back-0.06,0.0),float3(ink.a));
            return ink.rgb+back*(1.0-ink.a);
        }
        half4 main(float2 p) {
            float2 h = lensBox.zw/density;
            float2 q = (p-lensBox.xy)/density;
            float3 f = field(q,h);
            float a = cover(f.z);
            float shade = 0.0;
            if (a<1.0) {
                float sigma = mix(1.0,3.0,optical.x);
                float drop = field(q-float2(0,8),h).z;
                shade = 0.1*optical.x*(edge((drop+4.0)/sigma)-edge(drop/sigma));
                float hair = line(f.z,0.85)*min(mix(0.38,0.46,dark)*mix(0.3*(1.0-dark),1.0,1.0-abs(f.y))
                    /max(luma(ground(p)),0.35),0.9);
                shade += min((1.45+0.6*abs(f.y))*hair,0.95)*optical.x*(1.0-shade);
            }
            // Specular lip over the soft drop shadow; both are premultiplied.
            float rim = a < 1.0 ? rimLight(f.z,f.y) : 0.0;
            shade = rim+shade*(1.0-rim);
            if (a<=0.0) return half4(half3(rim*optical.w),half(shade*optical.w));
            float depth = max(-f.z,0.0);
            float3 col = seen(q,h);
            if (optical.z>0.0 && depth>0.0 && depth<14.0) {
                float2 way = float2(-0.258819*f.x+0.965926*f.y,0.965926*f.x+0.258819*f.y)
                    *(2.0*min(h.x,h.y)*optical.x/57.0);
                float3 w1 = seen(q+way,h), c1 = seen(q-way,h);
                float3 w2 = seen(q+2.0*way,h), c2 = seen(q-2.0*way,h);
                float3 w3 = seen(q+3.0*way,h), c3 = seen(q-3.0*way,h);
                float3 split = float3((w1.r+2.0*w2.r+3.0*w3.r)/6.0,
                    (3.0*col.g+2.0*(w1.g+c1.g)+w2.g+c2.g)/9.0,(c1.b+2.0*c2.b+3.0*c3.b)/6.0);
                col = mix(col,split,(1.0-depth/14.0)*smoothstep(0.0,1.0/density,depth)*optical.x);
            }
            float weight = optical.x*(1.0-smoothstep(0.16,0.4,depth/min(h.x,h.y)));
            float3 lit = faceLight(col,f.xy,f.z,mix(0.198,0.275,dark),mix(0.099,0.0825,dark));
            lit *= 1.0-innerShade(f.z,a,f.y);
            float3 rgb = mix(col,lit,weight)*a + rim*(1.0-a);
            return half4(half3(rgb*optical.w),half((a+shade*(1.0-a))*optical.w));
        }
        """;
    static final String TRACK = COMMON + BAR_FIELD + GROUND + TRACK_BODY;
    static final String LENS = COMMON + BAR_FIELD + GROUND + LENS_INPUTS + BAR_LENS_LIGHT + LENS_BODY;
    static final String FOLDER_TRACK = COMMON + FOLDER_FIELD + GROUND + TRACK_BODY;
    static final String FOLDER_LENS = COMMON + FOLDER_FIELD + GROUND + LENS_INPUTS + FOLDER_LENS_LIGHT + LENS_BODY;

    private BarShaders() {}
}
