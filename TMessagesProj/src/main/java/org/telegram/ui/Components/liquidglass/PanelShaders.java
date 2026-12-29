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
    // The live material always runs with frost = 0, so coarse() is never reached: keep it a stub
    // instead of four taps inlined into all seven seen() calls of the program.
    private static final String COARSE_NONE = """
        float3 coarse(float2 p) { return float3(image.eval(p).rgb); }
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
    static final String LIVE = INPUTS + COARSE_NONE + BarShaders.MATH + BODY;

    /*
     * SNAPSHOT for a menu that is flowing out of its control (engine.ts blobRect, blobSoft, melt, selfShape):
     * the panel's rect melted into the control's, plus the resting popup's shadow. Everything else is shared,
     * so with the control gone it paints the same glass as SNAPSHOT.
     */
    private static final String GOOEY_SHAPE = """
        uniform float4 trig;     // the control: centre from the panel's, half size, dp
        uniform float3 trigLook; // its radius dp, bridge softness dp (0 = no control), its glass's cover
        uniform float3 trigNeck; // neck width dp, edge fade amount, fade reach
        uniform float shadow;
        float3 trigShape(float2 q) {
            float2 p = q-trig.xy;
            float r = min(trigLook.x,min(trig.z,trig.w));
            float2 v = abs(p)-(trig.zw-r);
            float2 m = max(v,0.0);
            float d = length(m)+min(max(v.x,v.y),0.0)-r;
            float2 n = length(m)>0.0001 ? m/length(m) : (v.x>v.y ? float2(1,0) : float2(0,1));
            n *= float2(p.x<0.0 ? -1.0 : 1.0, p.y<0.0 ? -1.0 : 1.0);
            return float3(n,d);
        }
        float trigSoft(float2 q) {
            float k = trigLook.y;
            if (trigNeck.x>0.0) {
                float n = (q.x-trig.x)/trigNeck.x;
                k *= exp(0.2-sqrt(n*n+0.04));
            }
            if (trigNeck.y>0.0) {
                float back = smoothstep(-trig.w,-trig.w+2.0*trig.w*max(trigNeck.z,0.01),(q.y-trig.y)*sign(-trig.y));
                k *= mix(1.0,back,trigNeck.y);
            }
            return max(k,0.001);
        }
        float3 shape(float2 q) {
            float3 b = rectShape(q);
            if (trigLook.y<=0.0) return b;
            float3 t = trigShape(q);
            float k = trigSoft(q);
            float h = clamp(0.5+0.5*(t.z-b.z)/k,0.0,1.0);
            float2 n = mix(t.xy,b.xy,h);
            return float3(n/max(length(n),0.0001),mix(t.z,b.z,h)-k*h*(1.0-h));
        }
        float trigCover(float2 q) {
            if (trigLook.y<=0.0) return 1.0;
            float w = clamp(0.5+0.5*(rectShape(q).z-trigShape(q).z)/max(trigLook.y,1.0),0.0,1.0);
            return mix(1.0,trigLook.z,w);
        }
        """;
    static final String GOOEY = gooey();

    private static String gooey() {
        return SNAPSHOT
                .replace("float3 shape(float2 q) {", "float3 rectShape(float2 q) {")
                .replace("float3 face(float2 p) {", GOOEY_SHAPE + "float3 face(float2 p) {")
                .replace("if (a<=0.0) return half4(under*opacity);",
                        "float4 dropped = float4(0,0,0,shadow*(1.0-smoothstep(-10.0,10.0,shape(q-float2(0,3)).z)));\n"
                        + "if (a<=0.0) return half4(dropped*(trigCover(q)*opacity));")
                .replace("return half4(mix(under,glass,a)*opacity);",
                        "return half4((glass*a+dropped*(1.0-a))*(trigCover(q)*opacity));");
    }


    private static final String HQ_BODY = """
        float3 shape(float2 q) {
            float2 h=half0/density;
            float r=q.x<0.0 ? (q.y<0.0 ? radii.x : radii.w) : (q.y<0.0 ? radii.y : radii.z);
            return hqCorner(q,h,min(r/density,min(h.x,h.y)));
        }
        float3 hqSample(float2 p,float radius) {
            float3 sharp=float3(image.eval(p*density).rgb);
            return frost>0.0 && radius>0.0 ? mix(sharp,coarse(p*density),frost*hqUnit(radius/8.0)) : sharp;
        }
        float3 face(float2 p) {
            float2 q=(p-center)/density;
            float3 f=shape(q);
            float clearGlass=step(1.5,tone);
            float2 h=half0/density;
            float side=2.0*min(h.x,h.y);
            float3 c=hqFace(p/density,f,q,h,clearGlass)*(1.0-dim);
            c=mix(c,tint.rgb,tint.a);
            float d=shape(q-float2(0,8)).z/5.0;
            c*=1.0-0.06*(1.0-clearGlass)*hqUnit(hqFall(d*0.70710678)-hqFall((d+0.8)*0.70710678));
            return hqLight(c,f,side,clearGlass,1.0);
        }
        half4 main(float2 p) {
            float2 q=(p-center)/density;
            float3 f=shape(q);
            float a=hqCover(f.z);
            float4 under=outside>0.0 ? float4(image.eval(p)) : float4(0);
            float hair=hqHair(f.z,f.x,0.0);
            float4 glass=float4(a>0.0 ? face(p)*a : float3(0),a);
            float3 back=float3(image.eval(p).rgb);
            float shade=hqUnit(hair)*(1.0-a);
            float3 rim=back*(1.0-mix(0.25,0.30,step(2.0,density))*hair*(3.0-2.0*back));
            glass+=float4(clamp(rim,0.0,1.0)*shade,shade);
            return half4((glass+under*(1.0-glass.a))*opacity);
        }
        """;
    private static final String HQ_COMMON = BarShaders.MATH + GlassHqShaders.MATH + GlassHqShaders.REGULAR + HQ_BODY;
    static final String HQ_SNAPSHOT = INPUTS + COARSE_MIP + HQ_COMMON;
    static final String HQ_LIVE = INPUTS + COARSE_NONE + HQ_COMMON;
    static final String HQ_GOOEY = HQ_SNAPSHOT
            .replace("float3 shape(float2 q) {", "float3 rectShape(float2 q) {")
            .replace("float3 face(float2 p) {", hqGooeyShape() + "float3 face(float2 p) {")
            .replace("return half4((glass+under*(1.0-glass.a))*opacity);",
                    "float side=2.0*min(half0.x,half0.y)/density;\n"
                    + "float large=hqUnit((side-64.0)/96.0);\n"
                    + "float drop=mix(0.04,mix(0.4,0.6,dark),large)*0.3"
                    + "*hqFall(shape(q-float2(0,8)).z/mix(4.0,24.0,large));\n"
                    + "drop=min(drop,shadow);\n"
                    + "return half4((glass+float4(0,0,0,drop*(1.0-glass.a)))*(trigCover(q)*opacity));");

    private static String hqGooeyShape() {
        // Glass HQ's Gaussian union of two softened signed distances. Preserve the host's
        // neck envelope so an anchored menu never grows into another touch target.
        return GOOEY_SHAPE
                .replace(GOOEY_SHAPE.substring(GOOEY_SHAPE.indexOf("    float2 v = abs(p)"),
                                GOOEY_SHAPE.indexOf("float trigSoft")),
                        "    return hqCorner(p,trig.zw,r);\n}\n")
                .replace("float h = clamp(0.5+0.5*(t.z-b.z)/k,0.0,1.0);\n"
                                + "    float2 n = mix(t.xy,b.xy,h);\n"
                                + "    return float3(n/max(length(n),0.0001),mix(t.z,b.z,h)-k*h*(1.0-h));",
                        "float halfA=min(half0.x,half0.y)/density,halfB=min(trig.z,trig.w);\n"
                        + "float a=max(0.0,b.z+halfA),e=max(0.0,t.z+halfB);\n"
                        + "float ka=k*hqUnit(radii.x/density/max(halfA,0.001));\n"
                        + "float kb=k*hqUnit(trigLook.x/max(halfB,0.001));\n"
                        + "float ra=sqrt(a*a+1.57*ka*ka),rb=sqrt(e*e+1.57*kb*kb);\n"
                        + "float spread=max(k*distance(b.xy*a/max(ra,0.001),t.xy*e/max(rb,0.001)),0.001);\n"
                        + "float x=((ra-halfA)-(rb-halfB))/spread;\n"
                        + "float h=1.0/(1.0+exp(-1.702*x));\n"
                        + "float2 n=mix(b.xy,t.xy,h);\n"
                        + "return float3(n/max(length(n),0.0001),mix(ra-halfA,rb-halfB,h)"
                        + "-spread*0.3989*exp(-0.5*x*x));");
    }

    private PanelShaders() {}
}
