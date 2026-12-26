package org.telegram.ui.Components.liquidglass;

/** Original AGSL, using premultiplied backdrop colors (the backdrop is opaque). */
final class GlassShaders {
    private static final String INPUTS = """
        uniform shader mip;
        uniform float4 bounds;
        uniform float4 tint;
        uniform float density;
        uniform float amount;
        float sd(float2 q, float2 halfSize, float r) {
            float2 a = abs(q)-halfSize+r;
            return length(max(a,0.0))+min(max(a.x,a.y),0.0)-r;
        }
        """;
    static final String TRACK = INPUTS + """
        uniform float corner;
        half4 main(float2 p) {
            float2 q = p-bounds.xy;
            float d = sd(q,bounds.zw,corner);
            float k = 2.8*density;
            half3 col = mip.eval(p).rgb*0.40
                +(mip.eval(p+float2(k,0)).rgb+mip.eval(p-float2(k,0)).rgb
                 +mip.eval(p+float2(0,k)).rgb+mip.eval(p-float2(0,k)).rgb)*0.15;
            col = mix(col,half3(tint.rgb),half(amount));
            float lower = smoothstep(-bounds.w,bounds.w,q.y);
            float outline = 1.0-smoothstep(0.0,1.7*density,abs(d));
            col *= half(1.0-outline*(0.035+0.11*lower));
            float rim = outline*(0.04+0.15*(1.0-lower));
            return half4(mix(col,half3(1),half(rim))*half(tint.a),half(tint.a));
        }
        """;
    static final String LENS = INPUTS + """
        uniform shader image;
        uniform float lift;
        uniform float dispersion;
        half4 main(float2 p) {
            float2 q = p-bounds.xy;
            float2 h = bounds.zw;
            float r = min(h.x,h.y);
            float2 slope = float2(q.x-clamp(q.x, -h.x+r, h.x-r),q.y);
            float2 n = slope/max(length(slope), 0.001);
            float edge = exp(-abs(sd(q,h,r))/max(1.0,3.0*density));
            float2 zoom = bounds.xy+q*(0.95-0.09*lift);
            float2 uv = zoom-n*edge*(2.0+4.0*lift)*density;
            float2 split = n*edge*dispersion*density;
            half3 soft = mip.eval(uv).rgb;
            half3 col = half3(image.eval(uv-split).r,image.eval(uv).g,image.eval(uv+split).b);
            col = mix(col,soft,half(amount));
            col = mix(col,half3(tint.rgb),half(0.15+0.17*amount));
            col *= half(1.0-edge*max(0.0,n.y)*0.13);
            float sheen = edge*(0.07+max(0.0,-n.y)*0.23)
                +exp(-pow((q.y/h.y+0.55)*4.0,2.0))*0.07;
            return half4(mix(col,half3(1),half(sheen))*half(tint.a),half(tint.a));
        }
        """;
    private GlassShaders() {}
}
