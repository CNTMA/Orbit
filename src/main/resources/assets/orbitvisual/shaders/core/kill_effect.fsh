#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform KillFx { mat4 View; vec4 Origin; vec4 Effect; };
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 1) in vec3 local;
layout(location = 2) in float light;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;
float hash(float n) { return fract(sin(n * 127.1 + 17.73) * 43758.5453); }
mat2 turn(float a) { return mat2(cos(a), sin(a), -sin(a), cos(a)); }
float gaussian(float d) { return exp(-d * d); }

vec4 blackHole(vec2 p, float t, float seed) {
    float opening = 0.24 + 0.76 * smoothstep(0.0, 0.23, t);
    p /= opening * (1.0 - 0.8 * smoothstep(0.76, 1.0, t));
    p = turn(-0.2) * p;
    float r = length(p);
    float disk = length(vec2(p.x, p.y * 3.9));
    float angle = atan(p.y * 3.9, p.x);
    float streams = 0.64 + 0.36 * sin(82.0 * disk + 4.0 * sin(angle - 8.0*t) + 2.0 * angle);
    float hot = gaussian((disk - 0.46) * 8.1) * streams;
    hot *= 0.72 + 0.28 * cos(angle - 0.5);
    float voidMask = 1.0 - smoothstep(0.238, 0.25, r);
    hot *= 1.0 - voidMask * smoothstep(-0.05, 0.015, p.y);
    float ring = gaussian((r - .259) * 88.0);
    float lens = gaussian((length(vec2(p.x, p.y * .83)) - .28) * 45.0) * smoothstep(-.05, .15, p.y);
    float haze = exp(-7.3*r) * (1.0 - voidMask);
    float dust = 0.0;
    for (int i=0; i<12; ++i) {
        float n = float(i) + seed * 31.0;
        float life = fract(hash(n) + t * 1.55);
        float a = n * 2.4 + (1.0-life) * 4.7;
        vec2 dotPos = vec2(cos(a), .49*sin(a)) * (.27+.56*life);
        dust += gaussian(length(p-dotPos) * 142.0) * sin(life*3.14159);
    }
    float glow = hot + .86*ring + .70*lens + dust;
    vec3 rgb = mix(vec3(.012,.009,.025), vec3(.99,.33,.13), clamp(glow*2.7 + haze,0.0,1.0));
    rgb = mix(rgb, vec3(1,.88,.59), smoothstep(.3,1.0,glow));
    return vec4(rgb, clamp(voidMask + 1.6*glow + haze*.65,0.0,1.0));
}

// A tapered feather with a narrow illuminated shaft.
vec2 feather(vec2 p, vec2 a, vec2 b, float width) {
    vec2 axis = b-a;
    float u = clamp(dot(p-a,axis)/dot(axis,axis),0.0,1.0);
    float d = length(p-a-axis*u);
    float w = width * (.09 + .91 * sin(3.14159 * pow(u,.84)));
    float aa = max(fwidth(d), .0025);
    return vec2(1.0-smoothstep(w-aa,w+aa,d), exp(-d / max(.002,w*.35)) * (1.0-u*.65));
}

vec4 phoenix(vec2 p, float t, float seed) {
    p /= .64 + .36*smoothstep(0.0,.22,t);
    float flap = sin(t*TAU*1.72-.8);
    vec2 q = vec2(abs(p.x),p.y);
    vec2 shoulder = vec2(.02,.035), elbow = vec2(.34,.16+.15*flap), tip = vec2(.91,.40+.27*flap);
    vec2 plume = feather(q,shoulder,elbow,.067) + feather(q,elbow,tip,.05);
    for(int i=0;i<8;i++) {
        float s = float(i)/7.0;
        vec2 base = mix(shoulder,elbow,s*.85)+vec2(.13*s,.032);
        vec2 end = mix(vec2(.20,-.29+.08*flap),tip,s);
        end.y += .035*sin(s*7.0+t*11.0);
        plume = max(plume,feather(q,base,end,.044+.014*(1.0-s)));
    }
    for(int i=-2;i<=2;i++) {
        float s = float(i)*.5;
        vec2 tail = vec2(s*.22+.052*sin(t*9.0+s*2.7),-.78+.23*abs(s));
        plume = max(plume,feather(p,vec2(0,-.05),tail,.034));
    }
    plume = max(plume,feather(p,vec2(0,-.20),vec2(.016,.17),.069));
    plume = max(plume,feather(p,vec2(0,.09),vec2(.052,.265),.038));
    plume = max(plume,feather(p,vec2(.036,.235),vec2(.12,.22),.018));
    float halo = .26*exp(-dot(p*vec2(1.4,1),p*vec2(1.4,1))*8.0);
    float embers=0.0;
    for(int i=0;i<14;i++){
        float n=float(i)+seed*41.0, u=fract(t*1.42+hash(n));
        vec2 spark=vec2((hash(n+3.0)-.5)*(.35+u),-.08-u*.83);
        embers+=gaussian(length((p-spark)*vec2(1.8,1))*97.0)*sin(3.14159*u);
    }
    vec3 fire=mix(vec3(.96,.18,.035),vec3(1,.80,.24),clamp(plume.y*1.2 + embers,0.0,1.0));
    return vec4(fire,clamp(plume.x+halo+embers,0.0,1.0));
}

vec4 ice(vec2 p,float t,float seed) {
    float burst = smoothstep(.53,1.0,t), shards=0.0, facet=0.0;
    for (int i=0;i<11;i++) {
        float n=float(i)+seed*8.0, a=float(i)*2.39996+seed;
        vec2 dir=vec2(cos(a),sin(a));
        vec2 c=dir*(.28+.18*hash(n)+.46*burst);
        vec2 v=turn(-a)*(p-c);
        float len=(.09+.13*hash(n+1.0))*smoothstep(0.0,.27,t);
        float d=abs(v.x)/max(.002,len)+abs(v.y)/(.032+.035*hash(n+2.0));
        float shape=1.0-smoothstep(.86,1.04,d);
        shards=max(shards,shape); facet=max(facet,shape*(v.y>0.0 ? .92 : .32));
    }
    return vec4(mix(vec3(.14,.55,.99),vec3(.86,1,1),facet),shards*.92);
}
vec4 ascent(vec2 p,float t,float seed) {
    float y=(p.y+1.0)*.5, rise=t*t*.78;
    float ray=gaussian(p.x*7.0)*.19+gaussian(p.x*33.0)*.19;
    float lights=0.0;
    for(int i=0;i<13;i++) {
        float n=float(i)+seed*19.0, u=fract(hash(n)+t*.91);
        float x=(hash(n+2.0)-.5)*(.76-.42*u);
        lights+=gaussian(length(vec2((p.x-x)*1.8,y-u))*152.0)*sin(u*3.14159);
    }
    float rings=0.0;
    for(int i=0;i<3;i++) {
        float u=fract(t*1.4+float(i)/3.0);
        float d=length(vec2(p.x,(y-.05-u*.32)*7.0))-(.12+.32*u);
        rings+=gaussian(d*82.0)*(1.0-u)*.74;
    }
    float a=ray*(1.0-smoothstep(.15+rise,.56+rise,y))+lights+rings;
    return vec4(mix(vec3(.91,.65,.30),vec3(1,.96,.78),clamp(rings+lights,0.0,1.0)),min(1.0,a));
}
vec4 glitch(vec2 p,float t,float seed) {
    float k=floor((p.y+1.0)*25.0);
    float n=hash(k+floor(t*19.0)*59.0+seed*37.0);
    float bar=step(.78,n)*(1.0-smoothstep(.04,.25,abs(p.x-(n-.86)*6.0)));
    bar*=1.0-smoothstep(.03,.24,abs(fract((p.y+1.0)*25.0)-.5));
    return vec4(n>.89?vec3(1,.06,.55):vec3(.06,.98,1),bar*.80);
}
void main() {
    int mode=int(Effect.x+.5);
    float t=clamp(Effect.y,0.0,1.0), seed=Effect.z;
    vec4 c;
    if(uv.x>2.0) {
        int layer=int(floor((uv.x-4.0)*.5+.0001));
        vec2 tex=vec2(uv.x-4.0-float(layer)*2.0,uv.y);
        c=Effect.w>.5 ? texture(Sampler0,tex) : vec4(.66,.79,.92,1);
        if(c.a<.08) discard;
        c.rgb*=light;
        if(mode==2) {
            float ridges=abs(sin(local.y*23.0+4.0*sin(local.x*12.0+local.z*7.0))+0.55*sin(local.z*32.0-local.x*15.0));
            float frost=(1.0-smoothstep(.012,.105,ridges))*smoothstep(0.0,.2,t);
            float l=dot(c.rgb,vec3(.22,.67,.11));
            c.rgb=mix(c.rgb,mix(vec3(.09,.40,.65),vec3(.70,.94,1),l),.83);
            c.rgb=mix(c.rgb,vec3(.91,1,1),frost*.86);
        } else if(mode==4) {
            c.rgb=mix(c.rgb,vec3(1,.91,.69),.38+.55*t);
            c.a*=.90-.45*t;
        } else if(mode==5) {
            float band=clamp(floor(local.y*4.0),0.0,3.0);
            if(layer<4 && abs(band-float(layer))>.4) discard;
            if(layer>=4) {
                c.rgb=layer==4 ? vec3(0,.95,1):vec3(1,.02,.36);
                c.a*=.57;
            }
            c.rgb*=.72+.28*smoothstep(.10,.30,fract(local.y*68.0));
        }
    } else {
        if(mode==0) c=blackHole(uv,t,seed);
        else if(mode==2) c=ice(uv,t,seed);
        else if(mode==3) c=phoenix(uv,t,seed);
        else if(mode==4) c=ascent(uv,t,seed);
        else c=glitch(uv,t,seed);
        c.a*=smoothstep(0.0,.09,t);
    }
    c.a*=1.0-smoothstep(.78,1.0,t);
    if(c.a<.004) discard;
    fragColor=c;
}
