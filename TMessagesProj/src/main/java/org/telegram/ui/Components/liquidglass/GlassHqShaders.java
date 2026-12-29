package org.telegram.ui.Components.liquidglass;

/** Android port of Glass HQ's render/glass.frag and optics/recipe.ts.
 * Glass HQ and IPR notices: assets/licenses/glass-hq.txt. */
final class GlassHqShaders {
    static final String MATH = """
        // Shared regular/clear recipe and lighting from Glass HQ (CSS px mapped to dp).
        float hqUnit(float x) { return clamp(x,0.0,1.0); }
        float hqBend(float depth,float amount,float width) {
            float t=hqUnit(depth/max(width,0.001));
            return amount*(1.0-sqrt(t*(2.0-t)));
        }
        float3 hqTone(float3 c,float white,float black,float sat,float veil) {
            float y=luma(c);
            return (mix(black,white,y)+(c-y)*sat)*(1.0-veil)+veil;
        }
        float3 hqMaxLuma(float3 c,float maxLuma) {
            float y=luma(c);
            float scale=hqUnit(1.0-y*(1.0-maxLuma));
            return mix(float3(scale*y),scale*c,1.0+0.3*(1.0-scale));
        }
        float3 hqCorner(float2 q,float2 h,float r) {
            // Continuous corner, reducing to circular ends on short axes.
            float radius=max(r,0.001);
            float extent=radius*1.516390;
            float2 p=abs(q);
            float2 circle=clamp((1.516390-h/radius)/0.516390,0.0,1.0);
            float inset=mix(extent,radius,max(circle.x,circle.y));
            float2 v=p-h+inset;
            float2 u=max((p-h+extent)/extent,0.0);
            float along=length(u);
            float t=min(u.x,u.y)/max(max(u.x,u.y),0.0001);
            float ease=((((-0.5398552*t+1.8142069)*t-1.9336953)*t+0.3369532)*t+0.4460091);
            float sm=along+1.0-1.0/(1.0-t*t*hqUnit(along)*ease);
            float rd=length(max(1.516390*u-0.516390,0.0))/1.516390+1.0-1.0/1.516390;
            float2 c=mix(float2(sm),float2(rd),circle);
            float turn=u.y>u.x ? 1.0 : -1.0;
            float contour=mix(c.x,c.y,hqUnit(0.5-turn+turn*t))-1.0;
            float2 m=max(v,0.0);
            float2 n=length(m)>0.0001 ? normalize(m) : (v.x>v.y ? float2(1,0) : float2(0,1));
            n*=float2(q.x<0.0 ? -1.0 : 1.0,q.y<0.0 ? -1.0 : 1.0);
            return float3(n,min(max(v.x,v.y),0.0)+extent*contour);
        }
        float hqCover(float d) { return hqUnit(0.5-d*density); }
        float hqShine(float v,float a) { return v/((1.0-v)*(1.0/a-2.0)+1.0); }
        float hqLobe(float depth,float height,float co,float y,bool hard) {
            float t=hqUnit(depth/height);
            float band=hard ? mix(t<1.0 ? 1.0 : 0.0,1.0-t,0.75) : 1.0-t;
            return band*hqUnit(depth*density+0.5)*hqUnit((height-depth)*density+0.5)
                *hqUnit((y-co)/max(1.0-co,0.0001));
        }
        float hqHair(float d,float nx,float lifted) {
            float px=1.0/density;
            float height=px<0.5 ? 1.6*px : px;
            float co=cos(mix(mix(1.850049,1.308997,dark),2.094395,lifted));
            float depth=height-d;
            float env=(1.0-hqCover(d))*hqUnit(depth*density+0.5);
            return hqShine(hqUnit((nx-co)/(1.0-co))*env,mix(0.4,0.5,lifted))
                +hqShine(hqUnit((-nx-co)/(1.0-co))*env,mix(0.4,0.5,lifted));
        }
        float3 hqLight(float3 c,float3 f,float side,float kind,float amount) {
            float spread=mix(1.3962634,1.5707963,hqUnit((side-96.0)/96.0));
            float light=hqShine(hqLobe(-f.z,1.0,cos(spread),abs(f.y),true),0.5)
                +hqShine(hqLobe(-f.z,8.0,cos(spread*0.65),abs(f.y),false),0.075);
            float y=luma(c);
            float3 vivid=kind>0.5 && kind<1.5 ? (c-y)*1.3333+1.2667*y+0.2
                : (c-y)*1.1765+0.9118*y+0.1471;
            return mix(c,clamp(vivid,0.0,1.0),hqUnit(light*amount));
        }
        float hqFall(float z) {
            z=clamp(z,-2.0,2.0);
            float s=z*z;
            return hqUnit(0.5+z*((((-0.0005269*s+0.0076296)*s-0.0482727)*s+0.1836938)*s-0.565899));
        }
        float hqBlur(float dist,float side,float large,float clearGlass) {
            float inner=hqUnit((dist+0.5*side)/max(0.5*side-1.0,0.01));
            float a=mix(0.8*large,1.0,clearGlass),b=mix(0.4*large,0.5,clearGlass);
            float share=mix(a,b,inner)-(b-0.5)*hqUnit(dist+1.0)+(dist>=0.0 ? 0.5 : 0.0);
            return mix(5.0,0.75,clearGlass)*hqUnit(share);
        }
        """;
    static final String REGULAR = """
        // Implemented by the surface adapter: one sharp child and (where available) one cached blur.
        float3 hqSample(float2 p,float radius);
        float3 hqFace(float2 p,float3 f,float2 q,float2 h,float clearGlass) {
            float side=2.0*min(h.x,h.y);
            float large=hqUnit((side-64.0)/96.0)*(1.0-clearGlass);
            float2 ell=float2(q.x,q.y*h.x/max(h.y,0.001));
            float2 n=f.xy;
            if (large>0.0 && length(ell)>0.001) {
                float2 lean=mix(n,normalize(ell),0.5);
                n=lean/max(length(lean),0.001);
            }
            float depth=-f.z;
            float inner=hqBend(depth,-min(mix(0.50,0.65,clearGlass)*side,60.0),
                min(mix(0.25,0.36,clearGlass)*side,20.0));
            float3 c=hqSample(p+n*inner,hqBlur(f.z+inner,side,large,clearGlass));
            if (clearGlass<0.5) {
                float3 fill=hqSample(p,8.0);
                c=mix(c,mix(max(c,fill),min(c,fill),dark),0.9);
                c=mix(c,fill,0.5);
                float outerAlpha=0.6*hqUnit(f.z+1.0);
                if (outerAlpha>0.0) {
                    float outer=hqBend(depth,max(16.0,side*0.25),max(16.0,side*0.20));
                    c=mix(c,hqSample(p+n*outer,hqBlur(f.z+outer,side,large,0.0)),outerAlpha);
                }
                c=hqMaxLuma(c,mix(0.94,max(0.35,0.6*(1.0-large)),dark));
                c=hqTone(c,mix(1.03,1.125,dark),mix(0.4,0.125,dark),mix(1.2,1.3,dark),0.2*(1.0-dark));
                if (large>0.0) {
                    float shift=hqBend(depth,0.35*side,0.35*side);
                    float3 beyond=hqTone(hqSample(p+n*shift,min(0.35*side,160.0)*0.5),
                        mix(1.0,0.5,dark),mix(0.9,0.125,dark),mix(1.2,1.0,dark),0.0);
                    float y=hqUnit(luma(c));
                    float strength=mix(y,1.0-y,dark);
                    c=mix(c,beyond,pow(strength,4.0)*mix(0.5,0.8,dark)*large*hqUnit(1.0-f.z));
                }
            } else {
                c=hqTone(c,1.08,0.125,1.06,0.0);
            }
            return clamp(c,0.0,1.0);
        }
        """;

    private GlassHqShaders() {}
}
