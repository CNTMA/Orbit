#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 p;
layout(location = 1) flat in vec4 effect;
layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;
float bell(float x) { return exp(-x*x); }
float sat(float x) { return clamp(x, 0.0, 1.0); }
float noise1(float x) { return fract(sin(x*53.24+18.19)*43568.7); }
float line(float d, float width) { return 1.0-smoothstep(width, width+max(.002, fwidth(d)), abs(d)); }
mat2 turn(float a) { return mat2(cos(a),sin(a),-sin(a),cos(a)); }

// A bowed quill, with a tapered vane and a bright central shaft.
vec2 feather(vec2 q, vec2 a, vec2 b, float width, float bow) {
    vec2 axis=b-a;
    float u=clamp(dot(q-a,axis)/max(.0001,dot(axis,axis)),0.0,1.0);
    vec2 normal=normalize(vec2(-axis.y,axis.x));
    vec2 spine=a+axis*u+normal*(bow*sin(PI*u));
    float d=distance(q,spine);
    float w=width*(.045+pow(max(0.0,sin(PI*u)),.68))*(1.1-.27*u);
    float aa=max(.0025,fwidth(d));
    return vec2(1.0-smoothstep(w-aa,w+aa,d),bell(d/max(.003,w*.34))*(1.0-.52*u));
}

vec4 phoenix(vec2 q,float t,float seed) {
    float open=smoothstep(.01,.27,t);
    q /= .58+.42*open;
    float beat=sin(t*12.7-.85);
    q.y+=.045*sin(t*12.7);
    vec2 wing=vec2(abs(q.x),q.y);
    vec2 elbow=vec2(.31+.045*beat,.24+.19*beat), shoulder=vec2(.026,.06);
    vec2 tip=vec2(.95-.07*beat,.38+.29*beat);
    vec2 plume=feather(wing,shoulder,elbow,.085,-.035);
    plume=max(plume,feather(wing,elbow,tip,.06,.05));
    for (int i=0;i<8;i++) {
        float s=float(i)/7.0;
        vec2 root=mix(shoulder,elbow,.16+.83*s);
        vec2 end=mix(vec2(.20,-.26+.06*beat),tip,s);
        end.y-=.11*sin(s*PI);
        plume=max(plume,feather(wing,root,end,.042+.016*(1.0-s),-.047));
    }
    for (int i=-2;i<=2;i++) {
        float s=float(i)*.5;
        vec2 tail=vec2(.255*s+.048*sin(t*12.0+s*2.7),-.85+.31*abs(s));
        plume=max(plume,feather(q,vec2(.012,-.11),tail,.036,.048*sin(s*2.7+t*9.0)));
    }
    plume=max(plume,feather(q,vec2(0,-.25),vec2(.017,.20),.07,-.015));
    plume=max(plume,feather(q,vec2(.01,.12),vec2(.057,.29),.046,.012));
    plume=max(plume,feather(q,vec2(.047,.256),vec2(.135,.237),.019,.008));
    plume=max(plume,feather(q,vec2(.03,.242),vec2(-.063,.35+.025*beat),.015,-.008));
    float crest=bell(length((q-vec2(.06,.262))*vec2(1.0,1.7))*108.0);
    float r=length(q-vec2(0,.04));
    float sun=.18*bell((r-.41)*42.0)*open;
    float glow=.24*exp(-dot(q*vec2(1.3,1),q*vec2(1.3,1))*8.0);
    float filament=.6+.4*sin(wing.x*41.0-wing.y*24.0-8.0*t+seed*3.0);
    vec3 rgb=mix(vec3(.99,.16,.022),vec3(1,.83,.24),sat(.21+plume.y*.84+.11*filament));
    rgb=mix(rgb,vec3(1,.98,.79),crest);
    return vec4(rgb,sat(plume.x+sun+glow));
}

vec4 explosion(vec2 q,float t,float seed) {
    float u=1.0-pow(1.0-t,3.0);
    float r=length(q), a=atan(q.y,q.x);
    float edge=.13+.73*u;
    float lobes=.028*sin(a*7.0+seed*TAU+6.0*t)+.020*sin(a*11.0-8.0*t);
    float shell=bell((r-edge-lobes)*mix(13.0,36.0,t));
    float hot=bell(r/(.085+.30*u))*(1.0-smoothstep(.12,.67,t));
    float vortices=0.0;
    for(int i=0;i<7;i++) {
        float n=float(i);
        float angle=n*TAU/7.0+seed*TAU+.22*sin(n*3.0+4.0*t);
        vec2 center=vec2(cos(angle),sin(angle))*(.08+.36*u);
        vec2 v=q-center;
        float swirl=sin(atan(v.y,v.x)*3.0+length(v)*31.0-11.0*t+n);
        float size=(.10+.13*u)*(.81+.31*noise1(n+seed));
        vortices+=bell(length(v)/(size*(.83+.18*swirl)));
    }
    float fire=sat(.72*vortices)*(1.0-smoothstep(.30,.80,t));
    float rays=pow(max(0.0,cos(a*13.0+sin(a*4.0+seed))),18.0)
                *bell((r-edge*.76)*6.0)*(1.0-smoothstep(.22,.71,t));
    float flare=.20*exp(-abs(q.y)*49.0-abs(q.x)*3.0)*(1.0-smoothstep(.12,.57,t));
    float alpha=sat(hot+fire+.70*shell*(1.0-t)+.55*rays+flare);
    vec3 rgb=mix(vec3(.98,.17,.035),vec3(1,.65,.16),sat(.74*fire+.72*shell+rays));
    rgb=mix(rgb,vec3(1,.97,.72),sat(1.5*hot+.36*rays+flare));
    return vec4(rgb,alpha);
}

vec4 soul(vec2 q,float t,float seed) {
    q=turn(.08*sin(t*6.5+seed))*q;
    float below=sat((.20-q.y)/.89);
    q.x-=below*below*.23*sin(t*9.0+q.y*4.7+seed*3.0);
    // The hood meets three tapered streams at the shoulders.
    vec2 head=q-vec2(0,.21);
    float hood=length(head*vec2(1.0,1.12))-.275;
    float form=1.0-smoothstep(-.012,.013,hood);
    vec2 streams=vec2(0);
    for (int i=-1;i<=1;i++) {
        float side=float(i);
        vec2 top=vec2(side*.14,.12);
        vec2 tip=vec2(side*.14+.10*sin(t*8.0+side),-.77+.19*abs(side));
        streams=max(streams,feather(q,top,tip,.12-.02*abs(side),.06*sin(t*6.0+side*2.0)));
    }
    float edge=bell(hood*54.0);
    float cheek=bell(length((q-vec2(-.075,.28))*vec2(1.3,1.0))*7.5);
    vec2 eyes=vec2(abs(q.x)-.088,q.y-.22-.012*cos(t*5.0));
    float eye=1.0-smoothstep(.026,.034,length(eyes*vec2(1.0,.62)));
    vec3 rgb=mix(vec3(.065,.64,.65),vec3(.72,1.0,.90),sat(.31+edge*.57+cheek*.35+streams.y*.57));
    rgb=mix(rgb,vec3(.02,.23,.33),eye);
    vec2 halo=q-vec2(0,.607+.018*sin(t*8.0));
    float haloRing=bell((length(halo*vec2(1.0,3.6))-.18)*66.0);
    float aura=exp(-dot(q*vec2(2.0,1.4),q*vec2(2.0,1.4))*5.0)*.20;
    float gossamer=0.0;
    for (int j=0;j<2;j++) {
        float s=j==0?-1.0:1.0;
        float y=sat((.5-q.y)/1.31);
        float x=s*(.25+.19*sin(PI*y))+.056*sin(8.0*y+t*5.8+s);
        gossamer+=bell((q.x-x)*73.0)*sin(PI*y)*.43;
    }
    rgb=mix(rgb,vec3(.78,1.0,.82),haloRing);
    return vec4(rgb,sat(max(form*.91,streams.x*.84)+haloRing*.90+aura+gossamer));
}

vec4 groundRing(vec2 q,float t,int mode) {
    float r=length(q), a=atan(q.y,q.x);
    float radius=.09+.84*(1.0-pow(1.0-t,mode==1?3.5:2.1));
    float d=r-radius;
    float crest=line(d,.008)+.36*bell(d*36.0);
    float inset=line(d+.056,.005)*(.50+.45*cos(a*14.0+t*9.0));
    float dust=bell((d+.10)*14.0)*.15*(.65+.35*sin(a*11.0));
    vec3 rgb=mode==2?vec3(.30,.98,.82):mode==1?vec3(1,.51,.18):vec3(1,.76,.32);
    return vec4(mix(rgb,vec3(1),line(d,.003)*.54),sat((crest+inset+dust)*(1.0-.76*t)));
}

void main() {
    float t=effect.x, seed=effect.y;
    int mode=int(effect.z), layer=int(effect.w);
    vec4 c;
    if (layer==1) c=groundRing(p,t,mode);
    else if (layer==2) {
        float d=length(p);
        float core=exp(-d*d*14.0);
        vec3 spark=mode==2 ? vec3(.19,.96,.80) : vec3(1.0,.49,.11);
        c=vec4(mix(spark,vec3(1,.99,.86),core),core+.46*exp(-d*d*4.0));
    } else if (mode==0) c=phoenix(p,t,seed);
    else if (mode==1) c=explosion(p,t,seed);
    else c=soul(p,t,seed);
    c.a*=smoothstep(0.0,.055,t)*(1.0-smoothstep(.70,1.0,t));
    if (c.a<.004) discard;
    fragColor=c;
}
