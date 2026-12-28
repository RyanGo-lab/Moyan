#version 300 es
precision highp float;
in vec2 uv;
uniform sampler2D field,dyeColor,ceramic;
uniform int vessel;
uniform vec3 pigment,accent;
uniform float splitLoad;
uniform float wash,level;
out vec4 pixel;
float bell(float x,float w){return exp(-x*x/(w*w));}
void main(){
 vec2 p=(uv-.5)*2.32;
 vec4 clay=vec4(0.);
 float occlusion=0.;
 if(vessel!=0){
    clay=texture(ceramic,uv);
    occlusion=.27*texture(ceramic,uv-vec2(.009,.025)).a+.14*texture(ceramic,uv-vec2(.021,.032)).a;
    if(clay.a<.003){pixel=vec4(0.,0.,0.,occlusion);return;}
 }
 float r=length(p);
 vec2 u=p/max(.0001,r);
 float shadow=length(p-vec2(.033,.058));
 float light=dot(u,vec2(-.54,-.84));
 vec4 f=texture(field,p*.5+.5);
 vec2 stepUV=1./vec2(textureSize(field,0));
 vec2 uvf=p*.5+.5;
 vec2 filmSlope=vec2(texture(field,uvf+vec2(stepUV.x,0)).a-texture(field,uvf-vec2(stepUV.x,0)).a,
       texture(field,uvf+vec2(0,stepUV.y)).a-texture(field,uvf-vec2(0,stepUV.y)).a);
 float tilt=clamp((r-.59)/.34,0.,1.);
 vec3 porcelainNormal=normalize(vec3(-u*(tilt+.042*r),1.));
 float opacity=1.-smoothstep(.984,1.,r);
 // Ash celadon, with an incised line under the rolled lip.
 float speck=fract(sin(dot(floor(p*185.),vec2(34.13,73.7)))*1645.3)-.5;
 vec3 glaze=mix(vec3(.70,.762,.716),vec3(.953,.94,.866),.53+.32*light);
 vec3 c=glaze*(.946+.018*speck+.018*sin(218.*r+u.y));
 c-=vec3(.235,.18,.136)*bell(r-.73,.1)*(.88+.8*light);
 c+=vec3(.116,.104,.094)*bell(r-.871,.052)*(.74-.65*light);
 c-=vec3(.165,.116,.10)*bell(r-.826,.009);
 c+=.125*bell(r-.837,.008);
 c-=.245*smoothstep(.929,.998,r)*(1.-light*.52);
 c=mix(c,mix(vec3(.41,.275,.139),vec3(.92,.747,.448),.45+.38*light+.12*speck),.94*bell(r-.948,.009));
 c+=.23*bell(r-.96,.008)*max(0.,light);
 c-=wash*.16*bell(r-.889,.009)*vec3(1.3,.46,.33);
 if(vessel!=0){
   opacity=clay.a;
   c=clay.rgb/max(.003,opacity);
 }
 vec3 filmRay=reflect(vec3(0,0,-1),normalize(porcelainNormal-vec3(filmSlope*1.9,0)));
 float gleam=pow(max(0.,dot(filmRay,normalize(vec3(-.53,-.76,.4)))),21.);
 float bevel=pow(max(0.,dot(filmRay,normalize(vec3(.55,.72,.33)))),37.);
 vec2 whirl=p+filmSlope*.68+1.56*(f.rg-.502);
 // A folded veil across the reservoir, refracted by the surface velocity.
 float fold=whirl.y+.52*whirl.x+.155*sin(5.8*whirl.x+1.8*whirl.y+.5)+.032*sin(10.*whirl.y-9.*whirl.x);
 float ribbon=sin(19.*fold+.6*sin(12.*whirl.x));
 float tide=.13+.77*smoothstep(-.29,.27,fold+.035*ribbon)
           +.19*bell(fold+.17,.058)-.24*bell(fold-.29,.062)
           +.046*sin(38.*fold+2.4*whirl.x)+.022*sin(73.*fold-4.8*whirl.y);
 vec3 colour=mix(pigment,accent,splitLoad*smoothstep(.03,.97,tide));
 vec3 filmColor=colour+vec3(.78,.85,.96)*(gleam*.44+bevel*.69+length(filmSlope)*.08);
 c=mix(c,filmColor,f.a*(1.-smoothstep(.915,.956,r)));
 c+=.045*bell(r-.946,.009)*(.55+.45*light);
 float edge=.636+.019*level+.01*wash+.014*(f.r-.5);
 vec2 flow=(f.rg-vec2(.50196))*1.68;
 vec3 normal=normalize(vec3(flow-u*bell(r-edge,.022)*.28-p*.08,1));
 vec3 env=reflect(vec3(0,0,-1),normal);
 vec2 q=p+env.xy*.52;
 vec3 ground=mix(vec3(.56,.704,.674),vec3(.892,.92,.86),.69-.26*q.x-.35*q.y);
 if(vessel!=0){
    vec3 base=texture(ceramic,uv+flow*.021).rgb;
    ground=base*.82+vec3(.081,.115,.119);
    if(vessel==4 || vessel==6 || vessel==7)ground+=vec3(.064,.096,.105);
 }
 vec3 body=mix(colour*(.58+.31*level+.09*q.x+.1*q.y),ground,wash);
 body*=1.-(.17+.1*light)*smoothstep(.38,.69,r);
 body+=vec3(.036,.042,.041)*bell(q.y-.28,.33)*bell(q.x-.12,.42);
 float window=bell(q.x+.198,.331)*bell(q.y+.302-.15*q.x,.051);
 body+=vec3(.076,.08,.082)*window*(.62+.38*smoothstep(.004,.017,abs(q.x+.24)));
 body+=vec3(.078,.073,.065)*bell(q.x+.218,.26)*bell(q.y+.23-.14*q.x,.02);
 if(vessel!=0){
    vec2 ray=mat2(.93,.35,-.35,.93)*(q+vec2(.324,.32));
    float pane=(1.-smoothstep(.09,.101,abs(ray.x)))*(1.-smoothstep(.059,.068,abs(ray.y)));
    pane*=smoothstep(.004,.011,abs(ray.x+.022))*smoothstep(.002,.008,abs(ray.y-.012));
    body+=vec3(.34,.326,.287)*pane*(.71-.34*wash);
 }
 vec4 localDye=texture(dyeColor,uvf);
 vec3 dye=mix(pigment,localDye.rgb,localDye.a*wash);
 body=mix(body,dye,1.-exp(-f.b*5.1*wash));
 body*=1.-.12*bell(r-edge,.08)*(.9+light);
 body+=vec3(.091,.104,.117)*bell(q.x+.295,.34)*bell(q.y+.3,.178);
 body+=vec3(.061,.068,.082)*bell(q.x-.34,.138)*bell(q.y-.08,.285);
 float shine=pow(max(0.,dot(env,normalize(vec3(-.45,-.51,1)))),38.);
 shine+=.64*pow(max(0.,dot(env,normalize(vec3(.67,.42,.82)))),64.);
 body+=.63*shine*vec3(.85,.92,1.);
 body+=bell(r-edge+.008,.007)*(.175+.14*light);
 c=mix(c,body,1.-smoothstep(edge-.006,edge+.006,r));
 c+=.18*bell(r-edge-.008,.009)*(.7-.6*light);
 float ao=vessel!=0?occlusion:.69*(1.-smoothstep(.92,1.108,shadow));
 pixel=vec4(c*opacity,opacity+ao*(1.-opacity));
}
